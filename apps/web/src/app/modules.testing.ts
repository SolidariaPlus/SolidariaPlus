import { createFakeIdentityApi } from "@solidariaplus/app-features/testing";
import { createFakeContributionsApi } from "@solidariaplus/contributions-features/testing";
import { createFakeMemberApi } from "@solidariaplus/members-features/testing";
import { createFakeSavingsApi } from "@solidariaplus/savings-features/testing";
import { createFakeTellerApi } from "@solidariaplus/teller-features/testing";
import type { ModuleApis } from "./modules";

// Fakes of the domains listed in modules.ts.
export function createFakeApis(): ModuleApis {
  return {
    identityApi: createFakeIdentityApi(),
    memberApi: createFakeMemberApi(),
    savingsApi: createFakeSavingsApi(),
    contributionsApi: createFakeContributionsApi(),
    tellerApi: createFakeTellerApi(),
  };
}
