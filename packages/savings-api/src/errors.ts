export class SavingsApiError extends Error {
  readonly code: string;

  constructor(code: string, message?: string) {
    super(message ?? code);
    this.name = "SavingsApiError";
    this.code = code;
  }
}

const DEFAULT_MESSAGE = "Ocurrió un error inesperado. Intenta de nuevo.";

const MESSAGES_ES: Readonly<Record<string, string>> = {
  UNAUTHENTICATED: "Tu sesión no es válida. Inicia sesión de nuevo.",
  FORBIDDEN: "No tienes permiso para consultar esta cuenta.",
  VALIDATION_FAILED: "Revisa las fechas del periodo e intenta de nuevo.",
  ACCOUNT_NOT_FOUND: "No existe una cuenta de ahorros para este socio.",
  CONCURRENT_MODIFICATION: "La cuenta cambió mientras consultabas. Intenta de nuevo.",
  DEPENDENCY_UNAVAILABLE: "El servicio de ahorros no está disponible por el momento.",
  RATE_LIMITED: "Hay demasiadas consultas seguidas. Espera un momento e intenta de nuevo.",
  server_error: "El servicio de ahorros no está disponible por el momento.",
  network_error: "No pudimos conectar con el servicio de ahorros.",
  invalid_response: "Recibimos una respuesta inválida del servicio de ahorros.",
};

export function savingsErrorMessage(error: unknown): string {
  if (!(error instanceof SavingsApiError)) return DEFAULT_MESSAGE;
  return MESSAGES_ES[error.code] ?? DEFAULT_MESSAGE;
}
