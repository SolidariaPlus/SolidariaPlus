import { isAuthError } from "@solidariaplus/auth";

export class TellerApiError extends Error {
  readonly code: string;
  readonly transactionId: string | undefined;

  constructor(code: string, message?: string, transactionId?: string) {
    super(message ?? code);
    this.name = "TellerApiError";
    this.code = code;
    this.transactionId = transactionId;
  }
}

const DEFAULT_MESSAGE = "Ocurrió un error inesperado. Intenta de nuevo.";
const UNAVAILABLE = "El servicio de ventanilla no está disponible por el momento.";

const MESSAGES_ES: Readonly<Record<string, string>> = {
  UNAUTHENTICATED: "Tu sesión no es válida. Inicia sesión de nuevo.",
  FORBIDDEN: "No tienes permiso para esta operación.",
  NOT_FOUND: "No encontramos lo que buscabas.",
  VALIDATION_FAILED: "Revisa los datos e intenta de nuevo.",
  IDEMPOTENCY_KEY_REUSED: "Esta operación ya se registró con otros datos.",
  CONCURRENT_MODIFICATION: "La operación ya se está procesando.",
  DEPENDENCY_UNAVAILABLE: UNAVAILABLE,
  RATE_LIMITED: "Demasiados intentos. Espera 15 minutos.",
  SAME_PERSON_NOT_ALLOWED: "Debe autorizarlo otra persona.",
  MEMBER_NOT_ELIGIBLE: "El socio no está habilitado para esta operación.",
  INSUFFICIENT_FUNDS: "El socio no tiene saldo suficiente.",
  TELLER_SESSION_NOT_OPEN: "No tienes una caja abierta.",
  TELLER_SESSION_CASH_INSUFFICIENT: "No hay efectivo suficiente en la caja.",
  TELLER_SINGLE_OPERATION_LIMIT_EXCEEDED: "El valor supera el máximo por operación.",
  TELLER_ITEMS_TOTAL_MISMATCH: "El efectivo no coincide con el total.",
  TELLER_OPERATION_UNRESOLVED: "La operación quedó pendiente de confirmar.",
  TELLER_REVERSAL_WINDOW_EXPIRED: "Ya pasó el plazo para reversar esta operación.",
  TELLER_WITHDRAWAL_CODE_INVALID: "El código de retiro no es válido o ya venció.",
  server_error: UNAVAILABLE,
  network_error: "No pudimos conectar con el servicio de ventanilla.",
  invalid_response: "Recibimos una respuesta inválida del servicio de ventanilla.",
};

export function tellerErrorMessage(error: unknown): string {
  if (!(error instanceof TellerApiError)) return DEFAULT_MESSAGE;
  return MESSAGES_ES[error.code] ?? DEFAULT_MESSAGE;
}

/** After these, a money operation may or may not have been recorded. */
const UNKNOWN_OUTCOME = new Set([
  "TELLER_OPERATION_UNRESOLVED",
  "DEPENDENCY_UNAVAILABLE",
  "CONCURRENT_MODIFICATION",
  "network_error",
  "server_error",
  "invalid_response",
]);

export function outcomeUnknown(error: unknown): boolean {
  if (error instanceof TellerApiError) return UNKNOWN_OUTCOME.has(error.code);
  return !(isAuthError(error) && error.requiresSignIn);
}
