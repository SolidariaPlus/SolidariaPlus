import { hasRole, toUserMessage } from "@solidariaplus/auth";
import { useState } from "react";
import { useAuth } from "../auth/AuthContext";
import { SignOutSheet } from "../ui/SignOutSheet";
import { MemberTabs } from "./MemberTabs";
import { ProgressScreen } from "./ProgressScreen";
import { StatusScreen } from "./StatusScreen";

const MEMBER_ROLE = "MEMBER";

const FIRST_TIME = {
  title: "¿Primera vez?",
  items: [
    "Pide tu código de activación en la ventanilla de tu caja.",
    "Toca «Iniciar sesión» y luego «Activa tu cuenta con el código de ventanilla».",
  ],
};

const WHAT_TO_DO = {
  title: "Qué puedes hacer",
  items: [
    "Vuelve a intentarlo: cada intento usa un enlace nuevo y seguro.",
    "Si cerraste la ventana de inicio de sesión, empieza otra vez desde aquí.",
    "Si el problema sigue, acércate a la ventanilla de tu caja.",
    "Solidaria+ nunca te pedirá tu contraseña por teléfono, mensaje ni correo.",
  ],
};

/** The app is for members only; staff work in the web and desktop clients. */
function NotAMemberScreen() {
  const [signingOut, setSigningOut] = useState(false);
  return (
    <>
      <StatusScreen
        tone="warning"
        title="No tienes acceso a esta aplicación"
        description="La aplicación móvil es solo para socios. Si trabajas en la caja, usa la versión web o de escritorio."
        actionLabel="Cerrar sesión"
        onAction={() => setSigningOut(true)}
      />
      <SignOutSheet visible={signingOut} onClose={() => setSigningOut(false)} />
    </>
  );
}

/** Every screen follows from the state of the session. */
export function RootScreen() {
  const { state, signIn, retry } = useAuth();
  const start = () => void signIn();

  switch (state.status) {
    case "restoring":
      return <ProgressScreen message="Verificando tu sesión…" />;
    case "signing-in":
      return <ProgressScreen message="Te llevamos al inicio de sesión seguro de Solidaria+…" />;
    case "unreachable":
      return (
        <StatusScreen
          tone="warning"
          title="Sin conexión"
          description="No pudimos conectar con tu caja. Tu sesión sigue guardada en este teléfono."
          actionLabel="Reintentar"
          onAction={() => void retry()}
        />
      );
    case "failed":
      return (
        <StatusScreen
          tone="warning"
          title="No pudimos completar el inicio de sesión"
          description={toUserMessage(state.code)}
          actionLabel="Intentar de nuevo"
          onAction={start}
          hint={WHAT_TO_DO}
        />
      );
    case "anonymous":
      if (state.reason === "signed-out")
        return (
          <StatusScreen
            tone="success"
            title="Cerraste sesión"
            description="Tus datos quedan guardados en la caja."
            actionLabel="Volver a iniciar sesión"
            onAction={start}
          />
        );
      if (state.reason === "expired")
        return (
          <StatusScreen
            tone="info"
            title="Tu sesión terminó"
            description="Por seguridad, ingresa de nuevo para continuar."
            actionLabel="Iniciar sesión de nuevo"
            onAction={start}
          />
        );
      return (
        <StatusScreen
          tone="info"
          title="Tu caja en el teléfono"
          description="Consulta tu saldo, tus movimientos, tus cuotas, tus comprobantes, tu membresía y tu certificado."
          actionLabel="Iniciar sesión"
          onAction={start}
          hint={FIRST_TIME}
        />
      );
    case "authenticated":
      return hasRole(state.claims, MEMBER_ROLE) ? <MemberTabs /> : <NotAMemberScreen />;
  }
}
