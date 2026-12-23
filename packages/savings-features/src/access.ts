import { ROLES, type AccessRequirement } from "@solidariaplus/app-features";

/** Permissions of MS-03, which enforces them on every operation. */
export const CAN_VIEW_OWN_ACCOUNT: AccessRequirement = { roles: [ROLES.member] };

export const CAN_VIEW_ANY_ACCOUNT: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_REBUILD_ACCOUNT: AccessRequirement = { roles: [ROLES.board] };
