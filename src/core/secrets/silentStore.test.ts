import { join } from "node:path";
import type { Said } from "@shared/i18n/said";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  type DisposableCustody,
  disposableCustody,
} from "../../../tests/helpers/disposableCustody";
import { integrationKeys } from "../../../tests/helpers/integrationKeys";
import { scratchDir } from "../../../tests/helpers/scratchDirs";
import { secretsSignInValues } from "../forge/signInValues";
import { startSecrets } from "./wiring";

// Intent: issue #3433: a kept secret's use whose keyring stalls waits, asks again and goes on by itself; the time it spends waiting
// on the keyring is not the use's own five minutes; and the person is told
// that the keyring is not answering. The controller, protected owner and
// journal are the real ones; the store is a stand-in that reports silence as
// the Linux adapter does.
const MINUTE = 60_000;

/** Makes the store silent, or lets it answer again. */
function silence(custody: DisposableCustody, silent: boolean): void {
  custody.state = silent ? "unavailable" : "open";
  custody.silent = () => silent;
}

/** Passes `ms` of the fake clock a second at a time, with real turns between for the files a use writes. */
async function pass(ms: number): Promise<void> {
  for (let passed = 0; passed < ms; passed += 1_000) {
    await vi.advanceTimersByTimeAsync(1_000);
    await new Promise((resolve) => setImmediate(resolve));
  }
}

describe("a use whose store stops answering", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout", "Date"] });
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  async function begun() {
    let start = () => {};
    const starting = new Promise<void>((resolve) => {
      start = resolve;
    });
    let reached = () => {};
    const checked = new Promise<void>((resolve) => {
      reached = resolve;
    });
    const secrets = integrationKeys({
      beforeUse: async () => {
        reached();
        await starting;
      },
    });
    const values = secretsSignInValues(secrets.keys);
    const kept = await values.keep("invented-refresh-token", "GitHub sign-in: octo");
    if (!kept) throw new Error("The sign-in was not kept.");
    const spent: string[] = [];
    const used = values.use({
      host: "github.com",
      name: "GitHub",
      kept,
      use: "renew",
      work: async (value) => {
        spent.push(value);
        return "renewed";
      },
    });
    await checked;
    return { custody: secrets.custody, start, spent, used };
  }

  it("goes on once it answers, though the wait outlasted the use's own time", async () => {
    const f = await begun();
    await pass(2 * MINUTE);
    silence(f.custody, true);
    f.start();
    await pass(4 * MINUTE);
    expect(f.spent).toEqual([]);
    silence(f.custody, false);
    await pass(2_000);
    expect(await f.used).toEqual({ value: "renewed" });
    expect(f.spent).toEqual(["invented-refresh-token"]);
  });

  it("goes on once it answers, when it was asked during the stall", async () => {
    const secrets = integrationKeys();
    const values = secretsSignInValues(secrets.keys);
    const kept = await values.keep("invented-refresh-token", "GitHub sign-in: octo");
    if (!kept) throw new Error("The sign-in was not kept.");
    silence(secrets.custody, true);
    const work = vi.fn(async (value: string) => value);
    const used = values.use({ host: "github.com", name: "GitHub", kept, use: "read", work });
    await pass(4 * MINUTE);
    expect(work).not.toHaveBeenCalled();
    silence(secrets.custody, false);
    await pass(2_000);
    expect(await used).toEqual({ value: "invented-refresh-token" });
    expect(work).toHaveBeenCalledTimes(1);
  });

  it("gives the use up unspent, naming the silence, when no answer comes", async () => {
    const f = await begun();
    silence(f.custody, true);
    f.start();
    await pass(5 * MINUTE + 2_000);
    expect(await f.used).toEqual({ problem: "silent" });
    expect(f.spent).toEqual([]);
  });
});

describe("telling the person that the keyring is not answering", () => {
  function home() {
    const custody = disposableCustody();
    const setup = vi.spyOn(custody as Required<DisposableCustody>, "setup");
    let hear: (silent: boolean) => void = () => {};
    custody.onSilent = (heard) => {
      hear = heard;
    };
    const userData = scratchDir("secrets-silent-");
    const lines: Said[] = [];
    const pushed: string[] = [];
    const { secrets } = startSecrets({
      host: { custody },
      userData,
      worktreesDir: join(userData, "worktrees"),
      beforeUse: async () => {},
      supervisor: {
        cards: {
          get: () => undefined,
          values: () => [].values(),
          hostCards: { raiseHostCard: () => {}, withdrawHostCard: () => {} },
        },
        steer: {
          secretsUseStarted: () => {},
          secretsUseEnded: () => {},
          secretsAnswered: () => {},
        },
        hostOps: { setSecretsDecision: () => {} },
      },
      tasks: {
        get: () => undefined,
        onChange: () => () => {},
        closedSince: () => false,
        listedTasks: { setReader: () => {} } as never,
      },
      emit: (channel) => pushed.push(channel),
      homeName: () => "Lab server",
      note: (line) => lines.push(line),
    });
    return { custody, secrets, setup, lines, pushed, hear: (silent: boolean) => hear(silent) };
  }

  it("adds one feed line for a keyring that comes and goes, and has Settings read again each time", () => {
    const h = home();
    h.hear(true);
    h.hear(false);
    h.hear(true);
    expect(h.lines).toEqual([{ m: "secretsKeyringUnanswered", a: { computer: "Lab server" } }]);
    expect(h.pushed.filter((channel) => channel === "inf:secrets:changed")).toHaveLength(3);
  });

  it("shows Settings the silence without asking the store what else it lacks", async () => {
    const h = home();
    await h.secrets.view();
    h.setup.mockClear();
    silence(h.custody, true);
    expect(await h.secrets.view()).toMatchObject({ availability: "unavailable", unanswered: true });
    expect(h.setup).not.toHaveBeenCalled();
    silence(h.custody, false);
    expect(await h.secrets.view()).not.toHaveProperty("unanswered");
  });
});
