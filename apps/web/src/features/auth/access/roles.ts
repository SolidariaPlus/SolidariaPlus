import { hasAnyRole, type AuthClaims } from "@solidariaplus/auth";
import { DASHBOARD_TITLES, describeRoles } from "@solidariaplus/ui";

export const ROLES = {
  member: "MEMBER",
  teller: "TELLER",
  board: "BOARD",
  accountant: "ACCOUNTANT",
  externalConsultant: "EXTERNAL_CONSULTANT",
} as const;

export const ROLE_DASHBOARDS = [
  { role: ROLES.member, path: "/member", title: DASHBOARD_TITLES.MEMBER },
  { role: ROLES.teller, path: "/teller", title: DASHBOARD_TITLES.TELLER },
  { role: ROLES.board, path: "/board", title: DASHBOARD_TITLES.BOARD },
  { role: ROLES.accountant, path: "/accounting", title: DASHBOARD_TITLES.ACCOUNTANT },
  {
    role: ROLES.externalConsultant,
    path: "/consulting",
    title: DASHBOARD_TITLES.EXTERNAL_CONSULTANT,
  },
] as const;

export const FUNCTIONS = {
  president: "PRESIDENT",
  compliance: "COMPLIANCE",
} as const;

export interface AccessRequirement {
  readonly roles?: readonly string[];
  readonly functions?: readonly string[];
}

export const CAN_ISSUE_ACTIVATION_CODES: AccessRequirement = { roles: [ROLES.teller] };

/** Permissions of MS-01, which enforces them on every operation. */
export const CAN_LIST_MEMBERS: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_VIEW_MEMBER: AccessRequirement = {
  roles: [ROLES.teller, ROLES.board, ROLES.accountant],
};

export const CAN_REGISTER_CANDIDATES: AccessRequirement = { roles: [ROLES.teller] };

export const CAN_DECIDE_MEMBERSHIP: AccessRequirement = { roles: [ROLES.board] };

export const CAN_DOWNLOAD_CERTIFICATES: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_RESET_STAFF_AUTHENTICATOR: AccessRequirement = {
  roles: [ROLES.board],
  functions: [FUNCTIONS.president, FUNCTIONS.compliance],
};

export function dashboardPathForRoles(roles: readonly string[]): string | undefined {
  const distinctRoles = [...new Set(roles)];
  if (distinctRoles.length !== 1) return undefined;
  return ROLE_DASHBOARDS.find(({ role }) => role === distinctRoles[0])?.path;
}

export function satisfies(claims: AuthClaims | undefined, requirement: AccessRequirement): boolean {
  if (!claims) return false;
  const roleOk = !requirement.roles || hasAnyRole(claims, requirement.roles);
  const functionOk =
    !requirement.functions || requirement.functions.some((fn) => claims.functions.includes(fn));
  return roleOk && functionOk;
}

export function roleLabels(claims: AuthClaims | undefined): readonly string[] {
  return claims ? describeRoles(claims.roles, claims.functions) : [];
}
