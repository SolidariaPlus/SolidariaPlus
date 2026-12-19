import { createIdentityModule, type AppModule } from "@solidariaplus/app-features";
import type { AuthClient } from "@solidariaplus/auth";
import { createIdentityAccessApi, type IdentityAccessApi } from "@solidariaplus/identity-api";

// The domains that this client ships. A partial release lists only the deployed ones.
export interface ModuleApis {
  readonly identityApi: IdentityAccessApi;
}

export function createModules(
  client: AuthClient,
  overrides: Partial<ModuleApis> = {},
): AppModule[] {
  const {
    identityApi = createIdentityAccessApi({ baseUrl: client.config.issuer, fetch: client.fetch }),
  } = overrides;
  return [createIdentityModule(identityApi)];
}
