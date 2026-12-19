import {
  SessionExpiredPage,
  SignedOutPage,
  SignInErrorPage,
  protectedRoutes,
  type ProtectedRoutesOptions,
} from "@solidariaplus/app-features";
import { Route, Routes } from "react-router";
import { AuthCallbackPage } from "../features/auth/pages/AuthCallbackPage";
import { SignInRedirectPage } from "../features/auth/pages/SignInRedirectPage";

export type AppRoutesProps = ProtectedRoutesOptions;

export function AppRoutes({ sessionStorage, modules }: AppRoutesProps) {
  return (
    <Routes>
      <Route path="/signin" element={<SignInRedirectPage />} />
      <Route path="/callback" element={<AuthCallbackPage />} />
      <Route path="/signin-error" element={<SignInErrorPage />} />
      <Route path="/signed-out" element={<SignedOutPage />} />
      <Route path="/session-expired" element={<SessionExpiredPage />} />
      {protectedRoutes({ sessionStorage, modules })}
    </Routes>
  );
}
