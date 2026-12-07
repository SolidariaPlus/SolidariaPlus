import { Box, Stack } from "@mui/material";
import { ActionCard, PlaceholderCard } from "@solidariaplus/ui";
import { Link as RouterLink } from "react-router";
import {
  CAN_ISSUE_ACTIVATION_CODES,
  CAN_LIST_MEMBERS,
  CAN_REGISTER_CANDIDATES,
  CAN_RESET_STAFF_AUTHENTICATOR,
  ROLES,
  satisfies,
} from "../auth/access/roles";
import { useAuth } from "../auth/hooks/useAuth";
import { sessionWindow } from "../auth/session/session-start";
import {
  MemberCountsSection,
  MemberLookupSection,
  MyMembershipSection,
} from "../members/HomeSections";
import { AppShell } from "../shell/AppShell";
import { PageTitle } from "../shell/PageTitle";
import { formatTime } from "../../shared/format";

interface HomePageProps {
  readonly storage?: Storage;
  readonly title?: string;
  readonly dashboardRole?: string;
}

export function HomePage({ storage, title = "Tu inicio", dashboardRole }: HomePageProps) {
  const { claims } = useAuth();
  const session = claims ? sessionWindow(claims, storage) : undefined;
  const shownRoles = dashboardRole ? [dashboardRole] : (claims?.roles ?? []);
  const shows = (role: string) => shownRoles.includes(role);
  const canListMembers = shownRoles.some((role) => CAN_LIST_MEMBERS.roles?.includes(role));
  const canRegisterCandidates = shows(ROLES.teller) && satisfies(claims, CAN_REGISTER_CANDIDATES);
  const canIssueActivationCodes =
    (!dashboardRole || dashboardRole === ROLES.teller) &&
    satisfies(claims, CAN_ISSUE_ACTIVATION_CODES);
  const canResetStaffAuthenticator =
    (!dashboardRole || dashboardRole === ROLES.board) &&
    satisfies(claims, CAN_RESET_STAFF_AUTHENTICATOR);

  return (
    <AppShell>
      <PageTitle
        title={title}
        description={
          session
            ? `Sesión iniciada hoy a las ${formatTime(session.startedAt)}. Se cerrará a las ${formatTime(session.endsAt)}, al cumplir ${session.maxHours} horas.`
            : undefined
        }
      />
      <Stack spacing={2} sx={{ mb: 2 }}>
        {shows(ROLES.member) && <MyMembershipSection />}
        {canListMembers && <MemberCountsSection />}
        {shows(ROLES.accountant) && !canListMembers && <MemberLookupSection />}
      </Stack>
      <Box
        sx={{
          display: "grid",
          gap: 2,
          gridTemplateColumns: {
            xs: "1fr",
            sm: "repeat(2, minmax(0, 1fr))",
            lg: "repeat(3, minmax(0, 1fr))",
          },
        }}
      >
        {canListMembers && (
          <ActionCard
            title="Socios"
            description="Consulta el registro de socios, su estado y sus derechos vigentes."
            actionLabel="Ver socios"
            actionComponent={RouterLink}
            actionTo="/members"
          />
        )}
        {canRegisterCandidates && (
          <ActionCard
            title="Registrar candidato"
            description="Primer paso para que una persona sea socia de la caja."
            actionLabel="Registrar"
            actionComponent={RouterLink}
            actionTo="/members/new"
          />
        )}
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
        <PlaceholderCard
          title="Tus módulos aparecerán aquí"
          description="Ahorros, créditos, caja y contabilidad se mostrarán según tu rol cuando sus servicios estén disponibles."
        />
      </Box>
    </AppShell>
  );
}
