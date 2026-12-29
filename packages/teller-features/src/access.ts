import { ROLES, type AccessRequirement } from "@solidariaplus/app-features";

/** Permissions of MS-08, which enforces them on every operation. */
export const CAN_OPERATE_TILL: AccessRequirement = { roles: [ROLES.teller] };

export const CAN_REVIEW_OPERATIONS: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_AUTHORIZE_REVERSALS: AccessRequirement = { roles: [ROLES.board] };

export const CAN_VIEW_OWN_RECEIPTS: AccessRequirement = { roles: [ROLES.member] };
