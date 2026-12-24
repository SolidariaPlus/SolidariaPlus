import { Box, Stack, Typography } from "@mui/material";
import { ActionCard, SurfaceCard } from "@solidariaplus/ui";
import { useRemote } from "@solidariaplus/app-features";
import { useCallback } from "react";
import { Link as RouterLink } from "react-router";
import { CertificateAction, LoadError, Loading, MembershipDetails } from "./components";
import { useMemberApi } from "./MemberApiContext";

/** Live counts of the register, for the board's dashboard. */
export function MemberCountsSection() {
  const api = useMemberApi();
  const load = useCallback(() => api.countMembers(), [api]);
  const { data, error, reload } = useRemote(load, "members:counts");

  if (error) return <LoadError error={error} onRetry={reload} />;
  if (!data) return <Loading label="Consultando el registro de socios…" height={150} />;
  const metrics = [
    ["Socios activos", data.active, "ACTIVE"],
    ["Candidatos pendientes", data.pending, "PENDING"],
    ["Socios suspendidos", data.suspended, "SUSPENDED"],
  ] as const;
  return (
    <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", sm: "repeat(3, 1fr)" } }}>
      {metrics.map(([label, value, status]) => (
        <ActionCard
          key={status}
          title={label}
          description={
            <Typography component="span" variant="h2">
              {value}
            </Typography>
          }
          actionLabel="Ver lista"
          actionComponent={RouterLink}
          actionTo={`/members?status=${status}`}
        />
      ))}
    </Box>
  );
}

export function MyMembershipSection() {
  const api = useMemberApi();
  const load = useCallback(() => api.getMyMembership(), [api]);
  const { data, error, reload } = useRemote(load, "members:me");

  if (error) return <LoadError error={error} onRetry={reload} />;
  if (!data) return <Loading label="Consultando tu membresía…" height={320} />;
  return (
    <Stack spacing={2}>
      <MembershipDetails member={data} />
      {data.certificateNumber !== undefined && (
        <SurfaceCard>
          <CertificateAction memberId={data.memberId} />
        </SurfaceCard>
      )}
    </Stack>
  );
}
