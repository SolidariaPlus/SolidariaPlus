import { useCallback, useState } from "react";
import { operationItems, type Operation } from "./operation";

export interface Pending {
  readonly operation: Operation;
  readonly memberNumber: string;
}

function read(key: string): Pending | undefined {
  try {
    const stored = JSON.parse(localStorage.getItem(key) ?? "") as Pending;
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

/** The operation of this teller whose outcome is not known yet, kept even if the app closes. */
export function usePendingOperation(tellerSub: string) {
  const key = `teller.pending:${tellerSub}`;
  const [pending, hold] = useState(() => read(key));

  /**
   * Before sending, so that closing in mid-flight does not lose it. Refuses, and shows the other
   * one, when another window of this teller already waits for an answer.
   */
  const keep = useCallback(
    (sent: Pending) => {
      const other = read(key);
      const { idempotencyKey } = sent.operation.input;
      if (other && other.operation.input.idempotencyKey !== idempotencyKey) {
        hold(other);
        return false;
      }
      localStorage.setItem(key, JSON.stringify(withoutCode(sent)));
      return true;
    },
    [key],
  );
  const clear = useCallback(() => {
    localStorage.removeItem(key);
    hold(undefined);
  }, [key]);

  return { pending, keep, hold, clear };
}
