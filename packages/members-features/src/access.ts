import { ROLES, type AccessRequirement } from "@solidariaplus/app-features";

/** Permissions of MS-01, which enforces them on every operation. */
export const CAN_LIST_MEMBERS: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_VIEW_MEMBER: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };

export const CAN_REGISTER_CANDIDATES: AccessRequirement = { roles: [ROLES.teller] };

export const CAN_DECIDE_MEMBERSHIP: AccessRequirement = { roles: [ROLES.board] };

export const CAN_DOWNLOAD_CERTIFICATES: AccessRequirement = { roles: [ROLES.teller, ROLES.board] };
