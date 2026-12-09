import { Box, Button, Chip, Stack, Typography } from "@mui/material";
import { memberErrorMessage, type Member, type MemberStatus } from "@solidariaplus/member-api";
import { NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState, type ReactNode } from "react";
import { formatDate, formatDateTime } from "@solidariaplus/app-features";
import { BOND_TYPE_LABELS, formatBusinessDate, RESTRICTION_LABELS, STATUS_LABELS } from "./labels";
import { useMemberApi } from "./MemberApiContext";

const STATUS_COLORS: Readonly<Record<MemberStatus, "default" | "success" | "warning" | "info">> = {
  PENDING: "info",
  ACTIVE: "success",
  SUSPENDED: "warning",
  EXCLUDED: "default",
  WITHDRAWN: "default",
};

export function MemberStatusChip({ status }: { readonly status: MemberStatus }) {
  return <Chip size="small" color={STATUS_COLORS[status]} label={STATUS_LABELS[status]} />;
}

export function Loading({ label }: { readonly label: string }) {
  return (
    <Typography variant="body2" color="text.secondary" role="status">
      {label}
    </Typography>
  );
}

export function LoadError({
  error,
  onRetry,
}: {
  readonly error: unknown;
  readonly onRetry: () => void;
}) {
  return (
    <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
      <NoticeBanner tone="error">{memberErrorMessage(error)}</NoticeBanner>
      <Button variant="outlined" onClick={onRetry}>
        Reintentar
      </Button>
    </Stack>
  );
}

export function DataList({ items }: { readonly items: readonly (readonly [string, ReactNode])[] }) {
  return (
    <Box
      component="dl"
      sx={{
        m: 0,
        display: "grid",
        gap: 2,
        gridTemplateColumns: { xs: "1fr", sm: "repeat(2, minmax(0, 1fr))" },
      }}
    >
      {items.map(([term, value]) => (
        <Box key={term}>
          <Typography component="dt" variant="body2" color="text.secondary">
            {term}
          </Typography>
          <Typography component="dd" variant="body1" sx={{ m: 0 }}>
            {value}
          </Typography>
        </Box>
      ))}
    </Box>
  );
}

/** Register data and eligibility of one member, as MS-01 returns them. */
export function MembershipDetails({ member }: { readonly member: Member }) {
  const { eligibility } = member;
  const yesNo = (value: boolean) => (value ? "Sí" : "No");
  return (
    <Stack spacing={2}>
      <SurfaceCard>
        <Stack spacing={2}>
          <Stack direction="row" spacing={1.5} sx={{ alignItems: "center" }}>
            <Typography variant="h3" component="h2">
              Socio {member.memberNumber}
            </Typography>
            <MemberStatusChip status={member.status} />
          </Stack>
          <DataList
            items={[
              ["Vínculo común", BOND_TYPE_LABELS[member.bondType]],
              ["Registrado", formatDate(member.registeredAt)],
              [
                "Admitido",
                member.admissionDate ? formatBusinessDate(member.admissionDate) : "Aún no",
              ],
              ["Certificado de aportación", member.certificateNumber ?? "Sin certificado"],
            ]}
          />
        </Stack>
      </SurfaceCard>
      <SurfaceCard>
        <Stack spacing={2}>
          <Typography variant="h3" component="h2">
            Derechos vigentes
          </Typography>
          <DataList
            items={[
              ["Puede realizar transacciones", yesNo(eligibility.canTransact)],
              ["Puede solicitar crédito", yesNo(eligibility.canApplyForCredit)],
              ["Puede votar", yesNo(eligibility.canVote)],
              [
                "Restricciones",
                eligibility.restrictions.map((code) => RESTRICTION_LABELS[code]).join(", ") ||
                  "Ninguna",
              ],
            ]}
          />
          <Typography variant="caption" color="text.secondary">
            Vigente desde el {formatDateTime(eligibility.effectiveAt)}.
          </Typography>
        </Stack>
      </SurfaceCard>
    </Stack>
  );
}

export function CertificateAction({ memberId }: { readonly memberId: string }) {
  const api = useMemberApi();
  const [url, setUrl] = useState<string>();
  const [error, setError] = useState<string>();
  const [pending, setPending] = useState(false);

  const request = () => {
    setError(undefined);
    setPending(true);
    api
      .getCertificateLink(memberId)
      .then((link) => setUrl(link.downloadUrl))
      .catch((failure: unknown) => setError(memberErrorMessage(failure)))
      .finally(() => setPending(false));
  };

  return (
    <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
      {error && <NoticeBanner tone="error">{error}</NoticeBanner>}
      {url ? (
        <Button variant="contained" href={url} target="_blank" rel="noopener noreferrer">
          Abrir certificado (el enlace vence en 5 minutos)
        </Button>
      ) : (
        <Button variant="outlined" onClick={request} loading={pending}>
          Descargar certificado
        </Button>
      )}
    </Stack>
  );
}
