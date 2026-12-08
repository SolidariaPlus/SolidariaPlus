import { isAuthError } from "@solidariaplus/auth";
import type { IpcResult } from "@shared/ipc";

export async function toResult<T>(work: () => Promise<T>): Promise<IpcResult<T>> {
  try {
    return { ok: true, value: await work() };
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    return {
      ok: false,
      error: isAuthError(error)
        ? { code: error.code, message, status: error.status }
        : { code: "network_error", message },
    };
  }
}
