import { AuthError, type FetchLike } from "@solidariaplus/auth";
import type { DesktopBridge, IpcResult } from "@shared/ipc";

const WITHOUT_BODY = new Set([204, 205, 304]);

export function unwrap<T>(result: IpcResult<T>): T {
  if (result.ok) return result.value;
  const { code, message, status } = result.error;
  throw new AuthError(code, message, status);
}

/** A fetch for the API clients that runs in the main process, which adds the access token. */
export function createIpcFetch(bridge: DesktopBridge): FetchLike {
  return async (input, init) => {
    const url = input instanceof Request ? input.url : input.toString();
    const { status, statusText, headers, body } = unwrap(
      await bridge.apiRequest({
        url,
        method: init?.method ?? "GET",
        headers: Object.fromEntries(new Headers(init?.headers).entries()),
        body: typeof init?.body === "string" ? init.body : undefined,
      }),
    );
    return new Response(WITHOUT_BODY.has(status) ? null : body, {
      status,
      statusText,
      headers: headers.map(([name, value]): [string, string] => [name, value]),
    });
  };
}
