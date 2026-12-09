import {
  protectedRoutes,
  SessionExpiredPage,
  SignedOutPage,
  SignInErrorPage,
  useAuth,
  type ProtectedRoutesOptions,
} from "@solidariaplus/app-features";
import type { ReactNode } from "react";
import { Navigate, Route, Routes } from "react-router";
import { SignInPage } from "./auth/SignInPage";

/** The shared "session ended" pages sign in without navigating; this takes the user back home. */
function Anonymous({ children }: { readonly children: ReactNode }) {
  const { status } = useAuth();
  return status === "authenticated" ? <Navigate to="/" replace /> : children;
}

export function AppRoutes({ sessionStorage, modules }: ProtectedRoutesOptions) {
  return (
    <Routes>
      <Route path="/signin" element={<SignInPage />} />
      <Route
        path="/signin-error"
        element={
          <Anonymous>
            <SignInErrorPage />
          </Anonymous>
        }
      />
      <Route
        path="/signed-out"
        element={
          <Anonymous>
            <SignedOutPage />
          </Anonymous>
        }
      />
      <Route
        path="/session-expired"
        element={
          <Anonymous>
            <SessionExpiredPage />
          </Anonymous>
        }
      />
      {protectedRoutes({ sessionStorage, modules })}
    </Routes>
  );
}
