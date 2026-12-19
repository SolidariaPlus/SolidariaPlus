import { isAuthError } from "@solidariaplus/auth";
import {
  FullPageProgress,
  dashboardPathForRoles,
  useAuth,
  type SignInErrorState,
} from "@solidariaplus/app-features";
import { useEffect, useRef } from "react";
import { useNavigate } from "react-router";

export function AuthCallbackPage() {
  const { completeSignIn } = useAuth();
  const navigate = useNavigate();
  const started = useRef(false);

  useEffect(() => {
    if (started.current) return;
    started.current = true;
    completeSignIn()
      .then((claims) => {
        const destination = dashboardPathForRoles(claims.roles) ?? "/";
        if (import.meta.env.DEV) {
          console.info("[auth-flow] callback completed", {
            roles: claims.roles,
            destination,
          });
        }
        navigate(destination, { replace: true });
      })
      .catch((error: unknown) => {
        const state: SignInErrorState = {
          errorCode: isAuthError(error) ? error.code : "invalid_response",
        };
        if (import.meta.env.DEV) {
          console.warn("[auth-flow] callback failed", { code: state.errorCode });
        }
        navigate("/signin-error", { replace: true, state });
      });
  }, [completeSignIn, navigate]);

  return <FullPageProgress message="Verificando tu sesión…" />;
}
