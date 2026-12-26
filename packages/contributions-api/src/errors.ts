export class ContributionsApiError extends Error {
  readonly code: string;

  constructor(code: string, message?: string) {
    super(message ?? code);
    this.name = "ContributionsApiError";
    this.code = code;
  }
}

const DEFAULT_MESSAGE = "Ocurrió un error inesperado. Intenta de nuevo.";
const UNAVAILABLE = "El servicio de cuotas e intereses no está disponible por el momento.";

const MESSAGES_ES: Readonly<Record<string, string>> = {
  UNAUTHENTICATED: "Tu sesión no es válida. Inicia sesión de nuevo.",
  FORBIDDEN: "No tienes permiso para esta operación.",
  VALIDATION_FAILED: "Revisa los datos ingresados e intenta de nuevo.",
  MEMBER_NOT_FOUND: "El servicio de cuotas todavía no tiene registrado a este socio.",
  RATE_ABOVE_LEGAL_MAXIMUM: "La tasa supera el máximo legal permitido.",
  INVALID_MINUTES_REFERENCE:
    "Revisa el acta: necesita un número como ASM-2026/014 y una fecha que no sea futura.",
  DEPENDENCY_UNAVAILABLE: UNAVAILABLE,
  RATE_LIMITED: "Hay demasiadas solicitudes seguidas. Espera un momento e intenta de nuevo.",
  server_error: UNAVAILABLE,
  network_error: "No pudimos conectar con el servicio de cuotas e intereses.",
  invalid_response: "Recibimos una respuesta inválida del servicio de cuotas e intereses.",
};

export function contributionsErrorMessage(error: unknown): string {
  if (!(error instanceof ContributionsApiError)) return DEFAULT_MESSAGE;
  return MESSAGES_ES[error.code] ?? DEFAULT_MESSAGE;
}
