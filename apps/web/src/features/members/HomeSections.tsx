import { Box, Button, Stack, Typography } from "@mui/material";
import { ActionCard, FormField, SurfaceCard } from "@solidariaplus/ui";
import { useCallback, useState, type FormEvent } from "react";
import { Link as RouterLink, useNavigate } from "react-router";
import { CertificateAction, LoadError, Loading, MembershipDetails } from "./components";
import { useMemberApi } from "./MemberApiContext";
import { useRemote } from "./useRemote";

/** Live counts of the register, for the roles that may list members. */
export function MemberCountsSection() {
  const api = useMemberApi();
  const load = useCallback(() => api.countMembers(), [api]);
  const { data, error, reload } = useRemote(load);

  if (error) return <LoadError error={error} onRetry={reload} />;
  if (!data) return <Loading label="Consultando el registro de socios…" />;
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
  const { data, error, reload } = useRemote(load);

  if (error) return <LoadError error={error} onRetry={reload} />;
  if (!data) return <Loading label="Consultando tu membresía…" />;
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

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Accounting may read one member by identifier, but may not list the register. */
export function MemberLookupSection() {
  const navigate = useNavigate();
  const [memberId, setMemberId] = useState("");
  const [error, setError] = useState<string>();

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const value = memberId.trim();
    if (!UUID_PATTERN.test(value)) {
      setError("Escribe el identificador completo del socio.");
      return;
    }
    void navigate(`/members/${value}`);
  };

  return (
    <SurfaceCard>
      <Stack component="form" spacing={2} noValidate onSubmit={submit}>
        <Typography variant="h3" component="h2">
          Consultar un socio
        </Typography>
        <FormField
          label="Identificador del socio"
          value={memberId}
          autoComplete="off"
          errorText={error}
          onChange={(event) => {
            setMemberId(event.target.value);
            setError(undefined);
          }}
        />
        <Button type="submit" variant="contained" sx={{ alignSelf: "flex-start" }}>
          Consultar
        </Button>
      </Stack>
    </SurfaceCard>
  );
}
