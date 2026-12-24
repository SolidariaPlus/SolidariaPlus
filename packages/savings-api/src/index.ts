export { createSavingsApi, savingsEndpoint } from "./savings-api.js";
export type { SavingsApi, SavingsApiOptions } from "./savings-api.js";
export { SavingsApiError, savingsErrorMessage } from "./errors.js";
export { STATEMENT_MOVEMENT_LIMIT } from "./models.js";
export type {
  AccountStatement,
  AccountStatus,
  Movement,
  MovementType,
  SavingsAccount,
  StatementPeriod,
} from "./models.js";
