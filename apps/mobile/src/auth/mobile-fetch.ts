import type { FetchLike } from "@solidariaplus/auth";
import type { SecureValue } from "./secure-store";

/**
 * The app authenticates with tokens only. Android would otherwise keep the cookies of MS-17, and the
 * services demand a CSRF token from any unsafe request that carries one.
 *
 * It also remembers the latest ID token, which the auth client does not expose.
 */
export function createMobileFetch(
  tokenUrl: string,
  idTokens: SecureValue,
  baseFetch: FetchLike = (input, init) =>
    fetch(input instanceof URL ? input.toString() : input, init),
): FetchLike {
  return async (input, init) => {
    const response = await baseFetch(input, { ...init, credentials: "omit" });
    if (response.ok && String(input) === tokenUrl) {
      const body = (await response
        .clone()
        .json()
        .catch(() => undefined)) as { id_token?: unknown } | undefined;
      if (typeof body?.id_token === "string") await idTokens.write(body.id_token);
    }
    return response;
  };
}
