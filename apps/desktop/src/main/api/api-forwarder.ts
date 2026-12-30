import { AuthError, type FetchLike } from "@solidariaplus/auth";
import type { ApiRequest, ApiResponse, DesktopConfig } from "@shared/ipc";

const TIMEOUT_MS = 30_000;
const FORWARDED_HEADERS = new Set(["accept", "content-type", "x-correlation-id"]);

/**
 * The only calls the renderer may make with the user's token: MS-01 member management, MS-03 core
 * savings, MS-04 interest and contributions, MS-08 teller transactions, and the two staff
 * operations of MS-17.
 */
export function isAllowedRequest(config: DesktopConfig, url: string, method: string): boolean {
  if (method !== "POST") return false;
  if (url === `${config.apiEndpoint}/membership/member-management/graphql`) return true;
  if (url === `${config.savingsApiEndpoint}/savings/core-savings/graphql`) return true;
  if (url === `${config.savingsApiEndpoint}/savings/interest-and-contributions/graphql`)
    return true;
  if (url === `${config.savingsApiEndpoint}/cash/teller-transactions/graphql`) return true;
  if (!url.startsWith(`${config.issuer}/`)) return false;
  const path = url.slice(config.issuer.length);
  return (
    path === "/staff/authenticator-resets" ||
    /^\/members\/by-number\/\d{1,10}\/activation-codes$/.test(path)
  );
}

/** Calls the API Gateway from the main process, where CORS does not apply. */
export function createApiForwarder(config: DesktopConfig, authorizedFetch: FetchLike) {
  return async (request: ApiRequest): Promise<ApiResponse> => {
    if (!isAllowedRequest(config, request.url, request.method)) {
      throw new AuthError("FORBIDDEN", "The desktop client does not allow this request");
    }
    const headers = Object.fromEntries(
      Object.entries(request.headers).filter(([name]) => FORWARDED_HEADERS.has(name.toLowerCase())),
    );
    const response = await authorizedFetch(request.url, {
      method: request.method,
      headers,
      body: request.body,
      credentials: "omit",
      redirect: "error",
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    return {
      status: response.status,
      statusText: response.statusText,
      headers: [...response.headers.entries()],
      body: await response.text(),
    };
  };
}
