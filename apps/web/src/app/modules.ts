import { createIdentityModule, type AppModule } from "@solidariaplus/app-features";
import type { AuthClient } from "@solidariaplus/auth";
import { createIdentityAccessApi, type IdentityAccessApi } from "@solidariaplus/identity-api";
import { createMembersModule } from "@solidariaplus/members-features";
import { createMemberManagementApi, type MemberManagementApi } from "@solidariaplus/member-api";

// The domains that this client ships. A partial release lists only the deployed ones.
export interface ModuleApis {
  readonly identityApi: IdentityAccessApi;
  readonly memberApi: MemberManagementApi;
}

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
  } = overrides;
  return [createMembersModule(memberApi), createIdentityModule(identityApi)];
}
