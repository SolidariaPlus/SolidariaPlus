import { ElectronAuthProvider } from "../features/auth/context/ElectronAuthContext";
import type { ReactNode } from "react";

export function AppProviders({ children }: { readonly children: ReactNode }) {
  return <ElectronAuthProvider>{children}</ElectronAuthProvider>;
}
