import type { Card } from "@shared/cards";
import type { FrameAnswer } from "@shared/plugins/bridge";
import { type CardChoiceQuestion, cardChoiceQuestions, sameChoiceQuestion } from "../pi/cardLint";
import type { BroughtPick, CarriedDrafts } from "./cardDrafts";

/** The picks a new card starts with, and the ended card they were left on. */
export type CarriedFrom = { from: string; picks: BroughtPick[] };

/**
 * A repeated question starts with the captain's earlier picks
 * (docs/card-authoring.md, "A question asked again"): a new decision card
 * takes the picks left unsent on the one ended card of the same author and
 * task that asked the same question, by control name and exact option
 * values. Two ended cards that both hold one bring nothing over, since
 * nothing says which the captain meant.
 *
 * Its author is never told: what is brought over lives in the drafts alone
 * (`CardDrafts.giveBack`), which no agent reads.
 */
export class CarriedPicks {
  constructor(
    private readonly ended: { values(): Iterable<Card> },
    private readonly drafts: CarriedDrafts | undefined,
  ) {}

  /** What a new card would start with, undefined when nothing is brought over. */
  find(card: Card): CarriedFrom | undefined {
    const { drafts } = this;
    if (!drafts || !card.taskId || card.actions.length === 0 || card.author === "host")
      return undefined;
    const left = [...this.ended.values()].filter(
      (ended) => ended.author === card.author && ended.taskId === card.taskId,
    );
    if (left.length === 0) return undefined;
    const asked = cardChoiceQuestions(card.body);
    if (asked.length === 0) return undefined;
    const matches = left.flatMap((ended): CarriedFrom[] => {
      const unsent = drafts.unsentPicks(ended.id);
      if (unsent.length === 0) return [];
      const before = cardChoiceQuestions(ended.body);
      const picks = unsent.flatMap((answer): BroughtPick[] => {
        const question = asked.find(
          (one) =>
            one.name === answer.name && before.some((other) => sameChoiceQuestion(one, other)),
        );
        const given = question && answerIn(question, answer);
        return question && given ? [{ answer: given, options: question.values }] : [];
      });
      return picks.length > 0 ? [{ from: ended.id, picks }] : [];
    });
    return matches.length === 1 ? matches[0] : undefined;
  }

  /** A new card that is up takes what `find` read for it. */
  give(card: Card, carried: CarriedFrom | undefined): void {
    if (!carried) return;
    const answers = carried.picks.map(({ answer }) => answer);
    this.drafts?.giveBack(card.id, card.lifecycleId, { answers }, carried);
  }

  /** A card given its picks before the stage showed it keeps those its questions still match. Whether any is left. */
  settle(card: Card): boolean {
    let asked: CardChoiceQuestion[] | undefined;
    return (
      this.drafts?.keepBrought(card.id, card.lifecycleId, (name, options) => {
        asked ??= cardChoiceQuestions(card.body);
        return asked.some((question) =>
          sameChoiceQuestion(question, { name, values: [...options] }),
        );
      }) ?? false
    );
  }
}

/**
 * The pick as the new card's question holds it, under its option labels:
 * undefined for one that picks nothing, or that this question's controls
 * cannot hold - several values in a single choice, or an answer in the
 * captain's own words where it offers no row for one.
 */
function answerIn(question: CardChoiceQuestion, answer: FrameAnswer): FrameAnswer | undefined {
  const { name, values, written } = answer;
  if (values.length === 0 && written === undefined) return undefined;
  if (written !== undefined && !question.writeIn) return undefined;
  if (!question.several && values.length + (written === undefined ? 0 : 1) > 1) return undefined;
  const at = values.map((value) => question.values.indexOf(value));
  if (at.includes(-1)) return undefined;
  return {
    name,
    values,
    ...(values.length > 0 ? { labels: at.map((index) => question.labels[index] ?? "") } : {}),
    changed: true,
    ...(written === undefined ? {} : { written }),
  };
}
