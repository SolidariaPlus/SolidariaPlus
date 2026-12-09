import type { BondType, MemberStatus, Restriction } from "@solidariaplus/member-api";

export const STATUS_LABELS: Readonly<Record<MemberStatus, string>> = {
  PENDING: "Pendiente",
  ACTIVE: "Activo",
  SUSPENDED: "Suspendido",
  EXCLUDED: "Excluido",
  WITHDRAWN: "Retirado",
};

export const BOND_TYPE_LABELS: Readonly<Record<BondType, string>> = {
  SAME_GUILD_OR_INSTITUTION: "Mismo gremio o institución",
  COMMON_EMPLOYER: "Mismo empleador",
  FAMILY_GROUP: "Grupo familiar",
  NEIGHBOURHOOD: "Vecindad",
  OTHER_COOPERATIVE_MEMBERSHIP: "Socio de otra cooperativa",
};

export const RESTRICTION_LABELS: Readonly<Record<Restriction, string>> = {
  PENDING: "Admisión pendiente",
  SUSPENDED: "Membresía suspendida",
  EXCLUDED: "Excluido",
  WITHDRAWN: "Retirado",
  CONTRIBUTION_ARREARS: "Aportes atrasados",
  CREDIT_DELINQUENCY: "Crédito en mora",
  SETTLEMENT_IN_PROGRESS: "Liquidación en curso",
};

/** A business date (YYYY-MM-DD) as dd/mm/yyyy, without shifting it between time zones. */
export function formatBusinessDate(date: string): string {
  return date.split("-").reverse().join("/");
}

export function todayInGuayaquil(): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "America/Guayaquil" }).format(new Date());
}
