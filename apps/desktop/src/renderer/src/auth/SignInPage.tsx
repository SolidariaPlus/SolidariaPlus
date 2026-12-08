import { Button } from "@mui/material";
import { useAuth, type SignInErrorState } from "@solidariaplus/app-features";
import { isAuthError } from "@solidariaplus/auth";
import { SESSION_DURATION_ASIDE, StatusScreen } from "@solidariaplus/ui";
import { SIGN_IN_CANCELLED } from "@shared/ipc";
import { useState } from "react";
import { Navigate, useNavigate } from "react-router";

/** Waits for the user: opening a window unprompted would reopen it every time it is closed. */
export function SignInPage() {
  const { status, signIn, completeSignIn } = useAuth();
  const navigate = useNavigate();
  const [pending, setPending] = useState(false);

  if (status === "authenticated") return <Navigate to="/" replace />;

  const start = () => {
    setPending(true);
    signIn()
      .then(completeSignIn)
      .catch((error: unknown) => {
        setPending(false);
        const errorCode = isAuthError(error) ? error.code : "network_error";
        if (errorCode === SIGN_IN_CANCELLED) return;
        const state: SignInErrorState = { errorCode };
        navigate("/signin-error", { replace: true, state });
      });
  };

  return (
    <StatusScreen
      tone="info"
      title="Inicia sesión en Solidaria+"
      description="Se abrirá una ventana segura de la aplicación para escribir tus datos. Si aún no activas tu cuenta, puedes hacerlo desde esa misma ventana."
      action={
        <Button variant="contained" size="large" loading={pending} onClick={start}>
          Iniciar sesión
        </Button>
      }
      aside={SESSION_DURATION_ASIDE}
    />
  );
}
