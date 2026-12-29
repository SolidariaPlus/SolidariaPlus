import { createIdentityModule, type AppModule } from "@solidariaplus/app-features";
import type { AuthClient } from "@solidariaplus/auth";
import { createContributionsApi, type ContributionsApi } from "@solidariaplus/contributions-api";
import { createContributionsModule, MemberDuesPanel } from "@solidariaplus/contributions-features";
import { createIdentityAccessApi, type IdentityAccessApi } from "@solidariaplus/identity-api";
import { combineMemberPanels, createMembersModule } from "@solidariaplus/members-features";
import { createSavingsApi, type SavingsApi } from "@solidariaplus/savings-api";
import { createSavingsModule, MemberSavingsPanel } from "@solidariaplus/savings-features";
import { createElement } from "react";
import { createMemberManagementApi, type MemberManagementApi } from "@solidariaplus/member-api";
import { createTellerApi, type TellerApi } from "@solidariaplus/teller-api";
import { createTellerModule, WithdrawBalanceButton } from "@solidariaplus/teller-features";

// The domains that this client ships. A partial release lists only the deployed ones.
export interface ModuleApis {
  readonly identityApi: IdentityAccessApi;
  readonly memberApi: MemberManagementApi;
  readonly savingsApi: SavingsApi;
  readonly contributionsApi: ContributionsApi;
  readonly tellerApi: TellerApi;
}

/** What the savings domain adds to the register page of a member. */
const MemberPanels = combineMemberPanels(MemberSavingsPanel, MemberDuesPanel);

export function createModules(
  client: AuthClient,
  overrides: Partial<ModuleApis> = {},
): AppModule[] {
  const {
    identityApi = createIdentityAccessApi({ baseUrl: client.config.issuer, fetch: client.fetch }),
    memberApi = createMemberManagementApi({
      apiEndpoint: client.config.apiEndpoint,
      fetch: client.fetch,
    }),
    savingsApi = createSavingsApi({
      apiEndpoint: client.config.apiEndpoint,
      fetch: client.fetch,
    }),
    contributionsApi = createContributionsApi({
      apiEndpoint: client.config.apiEndpoint,
      fetch: client.fetch,
    }),
    tellerApi = createTellerApi({
      apiEndpoint: client.config.apiEndpoint,
      fetch: client.fetch,
    }),
  } = overrides;
  return [
    createSavingsModule(
      { savingsApi, memberApi },
      { balanceAction: createElement(WithdrawBalanceButton) },
    ),
    createContributionsModule({ contributionsApi, memberApi }),
    createTellerModule({ tellerApi, memberApi, savingsApi }),
    createMembersModule(memberApi, { MemberPanel: MemberPanels }),
    createIdentityModule(identityApi),
  ];
}
