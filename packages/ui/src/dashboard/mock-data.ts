// Demo data only: replace with API calls once the domain services expose their read models.

export interface MockPerson {
  readonly name: string;
  readonly account: string;
}

export interface MockMetric {
  readonly label: string;
  readonly value: string;
}

export interface MockRoleData {
  readonly metrics: readonly MockMetric[];
  readonly activity: readonly string[];
}

const ROLE_LABELS: Readonly<Record<string, string>> = {
  MEMBER: "Socio",
  TELLER: "Cajero",
  BOARD: "Junta directiva",
  ACCOUNTANT: "Contabilidad",
  EXTERNAL_CONSULTANT: "Consultoría externa",
};

const FUNCTION_LABELS: Readonly<Record<string, string>> = {
  PRESIDENT: "Presidencia",
  COMPLIANCE: "Cumplimiento",
};

export const DASHBOARD_TITLES = {
  MEMBER: "Inicio del socio",
  TELLER: "Panel de ventanilla",
  BOARD: "Panel de junta directiva",
  ACCOUNTANT: "Panel de contabilidad",
  EXTERNAL_CONSULTANT: "Panel de consultoría externa",
} as const;

// Keyed by the subject ids of the local synthetic seed of the identity service.
const PEOPLE: Readonly<Record<string, MockPerson>> = {
  "01930000-0000-7000-8000-000000000001": { name: "Ana Prueba", account: "ana.prue01" },
  "01930000-0000-7000-8000-000000000002": { name: "Fernanda Prueba", account: "fernanda.prue19" },
  "01930000-0000-7000-8000-000000000003": { name: "Esteban Ficticio", account: "esteban.fict20" },
  "01930000-0000-7000-8000-000000000004": { name: "Daniela Prueba", account: "daniela.prue13" },
  "01930000-0000-7000-8000-000000000005": { name: "Isabel Ejemplo", account: "isabel.ejem21" },
  "01930000-0000-7000-8000-000000000006": {
    name: "Sebastián Ficticio",
    account: "sebastian.fict26",
  },
};

const UNKNOWN_PERSON: MockPerson = { name: "Usuario de prueba", account: "usuario.demo" };

const ROLE_DATA: Readonly<Record<string, MockRoleData>> = {
  MEMBER: {
    metrics: [
      { label: "Saldo de ahorros", value: "$1.250,40" },
      { label: "Crédito vigente", value: "$3.800,00" },
      { label: "Próxima cuota", value: "15 dic" },
    ],
    activity: ["Depósito en ventanilla por $120,00", "Pago de cuota de crédito por $185,30"],
  },
  TELLER: {
    metrics: [
      { label: "Efectivo en caja", value: "$4.320,00" },
      { label: "Transacciones hoy", value: "27" },
      { label: "Activaciones pendientes", value: "4" },
    ],
    activity: ["Depósito del socio 1001 por $80,00", "Retiro del socio 1003 por $45,00"],
  },
  BOARD: {
    metrics: [
      { label: "Socios activos", value: "1.284" },
      { label: "Cartera de crédito", value: "$842.500" },
      { label: "Morosidad", value: "3,1 %" },
    ],
    activity: ["Acta de noviembre pendiente de firma", "2 créditos esperan aprobación"],
  },
  ACCOUNTANT: {
    metrics: [
      { label: "Asientos del mes", value: "356" },
      { label: "Conciliaciones abiertas", value: "2" },
      { label: "Cierre contable", value: "31 dic" },
    ],
    activity: ["Balance de comprobación generado", "Conciliación bancaria en revisión"],
  },
  EXTERNAL_CONSULTANT: {
    metrics: [
      { label: "Informes asignados", value: "3" },
      { label: "Hallazgos abiertos", value: "5" },
      { label: "Próxima entrega", value: "10 dic" },
    ],
    activity: ["Revisión de políticas de crédito", "Informe de riesgos en borrador"],
  },
};

export function describeRoles(
  roles: readonly string[],
  functions: readonly string[],
): readonly string[] {
  return [
    ...roles.map((role) => ROLE_LABELS[role] ?? role),
    ...functions.map((fn) => FUNCTION_LABELS[fn] ?? fn),
  ];
}

export function mockPersonFor(subject: string): MockPerson {
  return PEOPLE[subject] ?? UNKNOWN_PERSON;
}

export function mockRoleDataFor(role: string): MockRoleData | undefined {
  return ROLE_DATA[role];
}
