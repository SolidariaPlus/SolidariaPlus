import type { IdentityAccessApi } from "@solidariaplus/identity-api";
import { ActionCard } from "@solidariaplus/ui";
import { Link as RouterLink, Route } from "react-router";
import type { AppModule, HomeContext } from "../../modules";
import { IssueActivationCodePage } from "../activation-codes/IssueActivationCodePage";
import {
  CAN_ISSUE_ACTIVATION_CODES,
  CAN_RESET_STAFF_AUTHENTICATOR,
  ROLES,
  satisfies,
} from "../auth/access/roles";
import { RequireAuth } from "../auth/components/RequireAuth";
import { ResetAuthenticatorPage } from "../staff-authenticator/ResetAuthenticatorPage";
import { IdentityApiProvider } from "./IdentityApiContext";

function IdentityCards({ claims, dashboardRole }: HomeContext) {
  const canIssueActivationCodes =
    (!dashboardRole || dashboardRole === ROLES.teller) &&
    satisfies(claims, CAN_ISSUE_ACTIVATION_CODES);
  const canResetStaffAuthenticator =
    (!dashboardRole || dashboardRole === ROLES.board) &&
    satisfies(claims, CAN_RESET_STAFF_AUTHENTICATOR);
  return (
    <>
      {canIssueActivationCodes && (
        <ActionCard
          title="Emitir código de activación"
          description="Para que un socio active su cuenta o cree una nueva contraseña. El socio debe estar en ventanilla."
          actionLabel="Emitir código"
          actionComponent={RouterLink}
          actionTo="/activation-codes/new"
        />
      )}
      {canResetStaffAuthenticator && (
        <ActionCard
          title="Restablecer segundo factor"
          description="Para un miembro del personal que perdió o cambió su teléfono. La persona debe estar presente."
          actionLabel="Restablecer"
          actionComponent={RouterLink}
          actionTo="/staff/authenticator-resets"
        />
      )}
    </>
  );
}

/** Activation codes and the reset of the staff second factor (MS-17). */
export function createIdentityModule(api: IdentityAccessApi): AppModule {
  return {
    id: "identity",
    Provider: ({ children }) => <IdentityApiProvider api={api}>{children}</IdentityApiProvider>,
    routes: (
      <>
        <Route
          path="/activation-codes/new"
          element={
            <RequireAuth requirement={CAN_ISSUE_ACTIVATION_CODES}>
              <IssueActivationCodePage />
            </RequireAuth>
          }
        />
        <Route
          path="/staff/authenticator-resets"
          element={
            <RequireAuth requirement={CAN_RESET_STAFF_AUTHENTICATOR}>
              <ResetAuthenticatorPage />
            </RequireAuth>
          }
        />
      </>
    ),
    HomeCards: IdentityCards,
  };
}
