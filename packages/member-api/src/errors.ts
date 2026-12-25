export class MemberApiError extends Error {
  readonly code: string;
  /** Names of the inputs that MS-01 rejected. */
  readonly invalidFields: readonly string[];

  constructor(code: string, message?: string) {
    super(message ?? code);
    this.name = "MemberApiError";
    this.code = code;
    this.invalidFields = parseInvalidFields(message);
  }
}

const INVALID_FIELDS_PREFIX = "Invalid fields: ";

function parseInvalidFields(message: string | undefined): readonly string[] {
  if (!message?.startsWith(INVALID_FIELDS_PREFIX)) return [];
  return message
    .slice(INVALID_FIELDS_PREFIX.length)
    .split(",")
    .map((path) => path.trim().split(".").at(-1) ?? "")
    .filter((field) => field.length > 0);
}

export const DEFAULT_MEMBER_ERROR_MESSAGE = "Ocurrió un error inesperado. Intenta de nuevo.";

const MESSAGES_ES: Readonly<Record<string, string>> = {
  UNAUTHENTICATED: "Tu sesión no es válida. Inicia sesión de nuevo.",
  FORBIDDEN: "No tienes permiso para realizar esta acción.",
  VALIDATION_FAILED: "Revisa los datos marcados e intenta de nuevo.",
  NOT_FOUND: "No encontramos lo que buscas.",
  MEMBER_NOT_FOUND: "No encontramos ese socio en el registro.",
  MEMBER_NOT_ELIGIBLE: "El estado actual del socio no permite esta acción.",
  IDENTITY_NUMBER_INVALID: "La cédula no es válida. Revisa los 10 dígitos.",
  IDENTITY_NUMBER_ALREADY_REGISTERED: "Ya existe un registro con esa cédula.",
  BOND_TYPE_NOT_ACCEPTED: "La caja no admite ese tipo de vínculo común.",
  BOND_NOT_CERTIFIED:
    "El vínculo común todavía no está certificado. Espera unos segundos e intenta de nuevo.",
  ASSEMBLY_MINUTES_REQUIRED: "Registra el número y la fecha del acta de la Asamblea.",
  CONCURRENT_MODIFICATION: "Otra persona modificó este registro. Actualiza e intenta de nuevo.",
  DEPENDENCY_UNAVAILABLE: "El servicio de socios no está disponible por el momento.",
  ACCESS_RECORD_FAILED: "No pudimos registrar el acceso, así que no se entregó el documento.",
  server_error: "El servicio de socios no está disponible por el momento.",
  network_error: "No pudimos conectar con el servicio de socios.",
  invalid_response: "Recibimos una respuesta inválida del servicio de socios.",
};

export function memberErrorMessage(error: unknown): string {
  if (!(error instanceof MemberApiError)) return DEFAULT_MEMBER_ERROR_MESSAGE;
  return MESSAGES_ES[error.code] ?? DEFAULT_MEMBER_ERROR_MESSAGE;
}
