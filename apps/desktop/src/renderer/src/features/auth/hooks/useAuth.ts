import { useContext } from "react";
import { AuthContext } from "../context/ElectronAuthContext";
import type { AuthContextValue } from "../context/ElectronAuthContext";

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within an ElectronAuthProvider");
  return context;
}
