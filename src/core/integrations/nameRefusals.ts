import { INTEGRATION_KIND_NAMES, type IntegrationKind } from "@shared/integrations";
import type { IntegrationAnswer } from "./binding";
import type { IntegrationConnectionNames, IntegrationRow } from "./connectionNames";
import { IntegrationRefusal } from "./serviceTypes";

/** A connection's reference as `reconcileRows` gives it. */
export const CONNECTION_REF = /^c-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

/** Two holders never share a name: a name is how the crew and the first mate reach one. */
export function assertNameFree(
  names: IntegrationConnectionNames,
  name: string,
  except?: string,
): void {
  if (CONNECTION_REF.test(name.trim()))
    throw new IntegrationRefusal(
      `${name.trim()} reads as a connection's reference, which the app gives. Choose another name.`,
    );
  const holder = names.holder(name, { id: except });
  if (!holder) return;
  if ("row" in holder)
    throw new IntegrationRefusal(
      `An integration is already named ${names.rowName(holder.row)}. Choose another name.`,
    );
  if ("claim" in holder)
    throw new IntegrationRefusal(
      `An integration named ${name.trim()} is being added. Choose another name.`,
    );
  if ("app" in holder)
    throw new IntegrationRefusal(
      `${name.trim()} names the app's own ${holder.app} events. Choose another name.`,
    );
  throw new IntegrationRefusal(
    `${name.trim()} belongs to your ${holder.reserved} connection${holder.signedOut ? ", even while signed out" : ""}. Choose another name.`,
  );
}

/** The same for a sign-in of a kind, whose own rows and earlier try may hold the name. */
export function assertSignInNameFree(
  names: IntegrationConnectionNames,
  name: string,
  kind: IntegrationKind,
): void {
  const holder = names.holder(name, { kind });
  if (!holder) return;
  const kindName = INTEGRATION_KIND_NAMES[kind];
  if ("row" in holder) {
    const held = INTEGRATION_KIND_NAMES[holder.row.binding.kind];
    throw new IntegrationRefusal(
      `The ${held} named ${names.rowName(holder.row)} already uses that name, so ${kindName} cannot be added beside it. Remove that ${held} in Settings → Integrations, or ask your first mate to rename it, then sign in to ${kindName} again.`,
    );
  }
  throw new IntegrationRefusal(
    "claim" in holder
      ? `An integration named ${name} is being added, so ${kindName} cannot be added beside it until that ends. Then sign in to ${kindName} again.`
      : "app" in holder
        ? `${name} names the app's own ${holder.app} events, so ${kindName} cannot be added under it.`
        : `${name} belongs to your ${holder.reserved} connection, so ${kindName} cannot be added under it.`,
  );
}

/** The answer to a name or id no connection answers to, naming those connected. */
export function unknownName(
  names: IntegrationConnectionNames,
  name: string,
  rows: IntegrationRow[],
): IntegrationAnswer {
  const connected = rows.map((row) => names.rowName(row));
  return {
    text:
      connected.length > 0
        ? `No integration named "${name}". Connected: ${connected.join(", ")}.`
        : `No integration named "${name}": nothing is connected. The captain connects one in Settings → Integrations.`,
    refused: "invalid",
  };
}
