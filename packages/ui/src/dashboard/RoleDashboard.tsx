import { Box, Stack, Typography } from "@mui/material";
import { SurfaceCard } from "../components/cards";
import { describeRoles, mockPersonFor, mockRoleDataFor } from "./mock-data";

export interface RoleDashboardProps {
  readonly subject: string;
  readonly roles: readonly string[];
  readonly functions: readonly string[];
}

const GRID = {
  display: "grid",
  gap: 2,
  gridTemplateColumns: { xs: "1fr", sm: "repeat(3, minmax(0, 1fr))" },
} as const;

export function RoleDashboard({ subject, roles, functions }: RoleDashboardProps) {
  const person = mockPersonFor(subject);

  return (
    <Stack spacing={2} sx={{ mb: 2 }}>
      <SurfaceCard>
        <Typography variant="h3" component="h2">
          {person.name}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {person.account} · {describeRoles(roles, functions).join(", ") || "Sin rol"}
        </Typography>
        <Typography variant="caption" color="text.secondary">
          Datos de demostración
        </Typography>
      </SurfaceCard>
      {roles.map((role) => {
        const data = mockRoleDataFor(role);
        if (!data) return null;
        return (
          <Stack key={role} spacing={2}>
            <Box sx={GRID}>
              {data.metrics.map(({ label, value }) => (
                <SurfaceCard key={label}>
                  <Typography variant="body2" color="text.secondary">
                    {label}
                  </Typography>
                  <Typography variant="h2" component="p">
                    {value}
                  </Typography>
                </SurfaceCard>
              ))}
            </Box>
            <SurfaceCard>
              <Typography variant="h3" component="h2">
                Actividad reciente
              </Typography>
              <Box component="ul" sx={{ m: 0, mt: 1, pl: 2.5 }}>
                {data.activity.map((entry) => (
                  <Typography key={entry} component="li" variant="body2">
                    {entry}
                  </Typography>
                ))}
              </Box>
            </SurfaceCard>
          </Stack>
        );
      })}
    </Stack>
  );
}
