import { Box, Stack } from "@mui/material";
import { PlaceholderCard } from "@solidariaplus/ui";
import type { AppModule } from "../../modules";
import { useAuth } from "../auth/hooks/useAuth";
import { sessionWindow } from "../auth/session/session-start";
import { AppShell } from "../shell/AppShell";
import { PageTitle } from "../shell/PageTitle";
import { formatTime } from "../../shared/format";

interface HomePageProps {
  readonly storage?: Storage;
  readonly title?: string;
  readonly dashboardRole?: string;
  readonly modules?: readonly AppModule[];
}

export function HomePage({
  storage,
  title = "Tu inicio",
  dashboardRole,
  modules = [],
}: HomePageProps) {
  const { claims, memberSessionHours } = useAuth();
  const session = claims ? sessionWindow(claims, storage, memberSessionHours) : undefined;
  const shownRoles = dashboardRole ? [dashboardRole] : (claims?.roles ?? []);
  const context = { claims, shownRoles, dashboardRole };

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
        {modules.map(
          ({ id, HomeSections }) => HomeSections && <HomeSections key={id} {...context} />,
        )}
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
        {modules.map(({ id, HomeCards }) => HomeCards && <HomeCards key={id} {...context} />)}
        <PlaceholderCard
          title="Tus módulos aparecerán aquí"
          description="Ahorros, créditos, caja y contabilidad se mostrarán según tu rol cuando sus servicios estén disponibles."
        />
      </Box>
    </AppShell>
  );
}
