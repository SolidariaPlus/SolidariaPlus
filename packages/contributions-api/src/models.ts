export const DUE_TYPES = ["ORDINARY", "EXTRAORDINARY"] as const;

export type DueType = (typeof DUE_TYPES)[number];

/** Amounts are integer cents; days are YYYY-MM-DD business dates. */
export interface Due {
  readonly dueId: string;
  readonly type: DueType;
  /** YYYY-MM for ordinary dues; the minutes number for extraordinary ones. */
  readonly period: string;
  readonly dueDate: string;
  readonly amount: number;
  readonly outstanding: number;
  readonly minutesNumber: string | undefined;
  readonly minutesDate: string | undefined;
}

export interface ArrearsStatus {
  readonly inArrears: boolean;
  readonly overdueDuesCount: number;
  readonly overdueAmount: number;
  readonly since: string | undefined;
}

/** The dues that are still unpaid, oldest first. */
export interface MemberDues {
  readonly dues: readonly Due[];
  readonly totalOutstanding: number;
  readonly arrears: ArrearsStatus;
}

export interface InterestRate {
  readonly productCode: string;
  /** Annual fraction as a decimal string: 3.65 % is "0.0365". */
  readonly annualRate: string;
  readonly effectiveFrom: string;
  readonly setAt: Date;
}

export interface InterestReconciliation {
  readonly periodMonth: string;
  /** Cents with decimals, as a string. */
  readonly accrued: string;
  readonly credited: number;
  /** Credited minus accrued, in cents. */
  readonly difference: string;
  readonly tolerance: string;
  readonly withinTolerance: boolean;
}

export interface InterestRateInput {
  readonly productCode: string;
  readonly annualRate: string;
  readonly effectiveFrom: string;
}

export interface ExtraordinaryDueInput {
  readonly amount: number;
  readonly dueDate: string;
  readonly minutesNumber: string;
  readonly minutesDate: string;
}

export interface ExtraordinaryDueResult {
  readonly issuedCount: number;
  readonly alreadyIssuedCount: number;
}
