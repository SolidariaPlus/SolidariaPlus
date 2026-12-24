import { claimsFor, testConfig } from "@solidariaplus/app-features/testing";
import type { AuthClaims } from "@solidariaplus/auth";
import type { DesktopBridge } from "@shared/ipc";
import { vi } from "vitest";

export function createFakeBridge(initial?: AuthClaims) {
  let emit: (claims: AuthClaims | undefined) => void = () => {};
  const bridge = {
    getConfig: vi.fn<DesktopBridge["getConfig"]>(async () => ({
      ...testConfig,
      savingsApiEndpoint: testConfig.apiEndpoint,
    })),
    restoreSession: vi.fn<DesktopBridge["restoreSession"]>(async () => ({
      ok: true,
      value: initial,
    })),
    signIn: vi.fn<DesktopBridge["signIn"]>(async () => ({ ok: true, value: claimsFor() })),
    signOut: vi.fn<DesktopBridge["signOut"]>(async () => ({ ok: true, value: undefined })),
    onSessionChanged: vi.fn<DesktopBridge["onSessionChanged"]>((listener) => {
      emit = listener;
      return () => {};
    }),
    apiRequest: vi.fn<DesktopBridge["apiRequest"]>(),
    expire: () => emit(undefined),
  };
  return bridge satisfies DesktopBridge;
}
