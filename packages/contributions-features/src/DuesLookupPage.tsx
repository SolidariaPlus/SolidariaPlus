import { Box, Button, Stack, Typography } from "@mui/material";
import { PageTitle, satisfies, useAuth } from "@solidariaplus/app-features";
import { MemberNumberForm } from "@solidariaplus/members-features";
import { SurfaceCard } from "@solidariaplus/ui";
import { Link as RouterLink } from "react-router";
import { CAN_ISSUE_EXTRAORDINARY_DUE } from "./access";
import { useContributionsApis } from "./ContributionsContext";

export function DuesLookupPage() {
  const { memberApi } = useContributionsApis();
  const { claims } = useAuth();
  return (
    <Box sx={{ maxWidth: 560 }}>
      <PageTitle title="Cuotas de socios" description="Consulta lo que un socio tiene pendiente." />
      <Stack spacing={2}>
        <SurfaceCard>
          <MemberNumberForm
            memberApi={memberApi}
            submitLabel="Ver cuotas"
            destination={(memberId) => `/members/${memberId}/dues`}
          />
        </SurfaceCard>
        {satisfies(claims, CAN_ISSUE_EXTRAORDINARY_DUE) && (
          <SurfaceCard>
            <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
              <Typography variant="h3" component="h2">
                Cuota extraordinaria
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Emite a todos los socios activos una cuota aprobada en asamblea.
              </Typography>
              <Button variant="outlined" component={RouterLink} to="/dues/extraordinary">
                Emitir cuota extraordinaria
              </Button>
            </Stack>
          </SurfaceCard>
        )}
      </Stack>
    </Box>
  );
}
