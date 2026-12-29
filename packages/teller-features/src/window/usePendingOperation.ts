import { useCallback, useState } from "react";
import { operationItems, type Operation } from "./operation";

export interface Pending {
  readonly operation: Operation;
  readonly memberNumber: string;
}

function read(key: string): Pending | undefined {
  try {
    const stored = JSON.parse(sessionStorage.getItem(key) ?? "") as Pending;
    // Throws for anything that is not an operation that this screen wrote.
    operationItems(stored.operation).forEach(({ amount }) => amount.toFixed());
    return stored;
  } catch {
    return undefined;
  }
}

function withoutCode(pending: Pending): Pending {
  if (pending.operation.kind !== "withdrawal") return pending;
  const input = { ...pending.operation.input };
  delete (input as { withdrawalCode?: string }).withdrawalCode;
  return { ...pending, operation: { kind: "withdrawal", input } };
}

/** The operation of this teller whose outcome is not known yet, kept across reloads. */
export function usePendingOperation(tellerSub: string) {
  const key = `teller.pending:${tellerSub}`;
  const [pending, hold] = useState(() => read(key));

  /** Before sending, so that a reload in mid-flight does not lose it. */
  const keep = useCallback(
    (sent: Pending) => sessionStorage.setItem(key, JSON.stringify(withoutCode(sent))),
    [key],
  );
  const clear = useCallback(() => {
    sessionStorage.removeItem(key);
    hold(undefined);
  }, [key]);

  return { pending, keep, hold, clear };
}
