export const ACCOUNT_STATUSES = ["PENDING", "ACTIVE", "FROZEN", "CLOSED"] as const;
export const MOVEMENT_TYPES = ["CREDIT", "DEBIT", "INTEREST"] as const;

/** MS-03 returns at most this many movements for one period. */
export const STATEMENT_MOVEMENT_LIMIT = 500;

export type AccountStatus = (typeof ACCOUNT_STATUSES)[number];
export type MovementType = (typeof MOVEMENT_TYPES)[number];

/** Amounts are integer cents. */
export interface SavingsAccount {
  readonly accountId: string;
  readonly status: AccountStatus;
  readonly currencyCode: string;
  readonly openedAt: Date;
  readonly balance: number;
  readonly availableBalance: number;
  readonly heldBalance: number;
}

export interface Movement {
  readonly movementId: string;
  readonly type: MovementType;
  readonly recordedAt: Date;
  /** Negative for debits. */
  readonly amount: number;
  readonly descriptionCode: string | undefined;
}

/** Business dates (YYYY-MM-DD) in America/Guayaquil, both included. */
export interface StatementPeriod {
  readonly from: string;
  readonly to: string;
}

export interface AccountStatement {
  readonly openingBalance: number;
  readonly closingBalance: number;
  readonly movements: readonly Movement[];
}
