import { ROLES, type AccessRequirement } from "@solidariaplus/app-features";

/** Permissions of MS-04, which enforces them on every operation. */
export const CAN_VIEW_OWN_DUES: AccessRequirement = { roles: [ROLES.member] };

export const CAN_VIEW_MEMBER_DUES: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_ISSUE_EXTRAORDINARY_DUE: AccessRequirement = { roles: [ROLES.board] };

export const CAN_VIEW_RATES: AccessRequirement = { roles: [ROLES.board, ROLES.accountant] };

export const CAN_SET_RATE: AccessRequirement = { roles: [ROLES.board] };

export const CAN_RECONCILE_INTEREST: AccessRequirement = { roles: [ROLES.accountant] };
