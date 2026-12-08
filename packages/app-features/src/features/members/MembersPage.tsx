import {
  Box,
  Button,
  Link,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { BOND_TYPES, MEMBER_STATUSES, type MemberQuery } from "@solidariaplus/member-api";
import { BackLink, FormField, SurfaceCard } from "@solidariaplus/ui";
import { useCallback, useState, type FormEvent } from "react";
import { Link as RouterLink, useSearchParams } from "react-router";
import { formatDate } from "../../shared/format";
import { CAN_REGISTER_CANDIDATES, satisfies } from "../auth/access/roles";
import { useAuth } from "../auth/hooks/useAuth";
import { AppShell } from "../shell/AppShell";
import { PageTitle } from "../shell/PageTitle";
import { LoadError, Loading, MemberStatusChip } from "./components";
import { BOND_TYPE_LABELS, STATUS_LABELS } from "./labels";
import { useMemberApi } from "./MemberApiContext";
import { SelectField } from "./SelectField";
import { useRemote } from "./useRemote";

export function MembersPage() {
  const { claims } = useAuth();
  const [params, setParams] = useSearchParams();
  const status = MEMBER_STATUSES.find((value) => value === params.get("status"));
  const bondType = BOND_TYPES.find((value) => value === params.get("bondType"));
  const memberNumber = params.get("memberNumber") ?? "";

  const filter = (name: string, value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set(name, value);
    else next.delete(name);
    setParams(next, { replace: true });
  };

  return (
    <AppShell>
      <BackLink component={RouterLink} to="/">
        Volver a mi inicio
      </BackLink>
      <Box sx={{ mt: 2 }}>
        <PageTitle
          title="Socios"
          description="Registro de socios de la caja. Por privacidad se identifican por su número."
        />
      </Box>
      <Stack spacing={2}>
        {satisfies(claims, CAN_REGISTER_CANDIDATES) && (
          <Button
            variant="contained"
            component={RouterLink}
            to="/members/new"
            sx={{ alignSelf: "flex-start" }}
          >
            Registrar candidato
          </Button>
        )}
        <SurfaceCard>
          <Box
            sx={{
              display: "grid",
              gap: 2,
              gridTemplateColumns: { xs: "1fr", md: "repeat(3, minmax(0, 1fr))" },
              alignItems: "start",
            }}
          >
            <SelectField
              label="Estado"
              value={status ?? ""}
              options={[
                ["", "Todos"],
                ...MEMBER_STATUSES.map((value) => [value, STATUS_LABELS[value]] as const),
              ]}
              onChange={(value) => filter("status", value)}
            />
            <SelectField
              label="Vínculo común"
              value={bondType ?? ""}
              options={[
                ["", "Todos"],
                ...BOND_TYPES.map((value) => [value, BOND_TYPE_LABELS[value]] as const),
              ]}
              onChange={(value) => filter("bondType", value)}
            />
            <NumberSearch
              key={memberNumber}
              initial={memberNumber}
              onSearch={(value) => filter("memberNumber", value)}
            />
          </Box>
        </SurfaceCard>
        <MemberResults
          key={params.toString()}
          query={{ status, bondType, memberNumber: memberNumber || undefined }}
        />
      </Stack>
    </AppShell>
  );
}

function NumberSearch({
  initial,
  onSearch,
}: {
  readonly initial: string;
  readonly onSearch: (value: string) => void;
}) {
  const [value, setValue] = useState(initial);
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    onSearch(value);
  };
  return (
    <Stack
      component="form"
      direction="row"
      spacing={1}
      onSubmit={submit}
      sx={{ alignItems: "flex-end" }}
    >
      <FormField
        label="Número de socio"
        value={value}
        autoComplete="off"
        onChange={(event) => setValue(event.target.value.replace(/\D/g, "").slice(0, 10))}
        inputProps={{ inputMode: "numeric" }}
      />
      <Button type="submit" variant="outlined" size="large">
        Buscar
      </Button>
    </Stack>
  );
}

function MemberResults({ query }: { readonly query: MemberQuery }) {
  const api = useMemberApi();
  const [cursors, setCursors] = useState<readonly string[]>([]);
  const after = cursors.at(-1);
  const { status, bondType, memberNumber } = query;
  const load = useCallback(
    () => api.listMembers({ status, bondType, memberNumber, after }),
    [api, status, bondType, memberNumber, after],
  );
  const { data, error, loading, reload } = useRemote(load);

  if (error) return <LoadError error={error} onRetry={reload} />;
  if (loading || !data) return <Loading label="Cargando socios…" />;
  if (data.members.length === 0) {
    return (
      <SurfaceCard dashed>
        <Typography variant="body2" color="text.secondary">
          No hay socios que coincidan.
        </Typography>
      </SurfaceCard>
    );
  }
  const { endCursor, hasNextPage } = data;
  return (
    <SurfaceCard>
      <Stack spacing={2}>
        <Typography variant="body2" color="text.secondary" role="status">
          {data.totalCount === 1 ? "1 socio" : `${data.totalCount} socios`}
        </Typography>
        <TableContainer>
          <Table size="small" aria-label="Socios">
            <TableHead>
              <TableRow>
                <TableCell>Número</TableCell>
                <TableCell>Estado</TableCell>
                <TableCell>Vínculo común</TableCell>
                <TableCell>Registrado</TableCell>
                <TableCell>Certificado</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {data.members.map((member) => (
                <TableRow key={member.memberId} hover>
                  <TableCell>
                    <Link component={RouterLink} to={`/members/${member.memberId}`}>
                      {member.memberNumber}
                    </Link>
                  </TableCell>
                  <TableCell>
                    <MemberStatusChip status={member.status} />
                  </TableCell>
                  <TableCell>{BOND_TYPE_LABELS[member.bondType]}</TableCell>
                  <TableCell>{formatDate(member.registeredAt)}</TableCell>
                  <TableCell>{member.certificateNumber ?? "—"}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
        <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
          <Button disabled={cursors.length === 0} onClick={() => setCursors(cursors.slice(0, -1))}>
            Anterior
          </Button>
          <Button
            disabled={!hasNextPage || !endCursor}
            onClick={() => endCursor && setCursors([...cursors, endCursor])}
          >
            Siguiente
          </Button>
        </Stack>
      </Stack>
    </SurfaceCard>
  );
}
