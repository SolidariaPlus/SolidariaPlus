import { Box, Button, Stack, Typography } from "@mui/material";
import { BackLink, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useCallback, useState } from "react";
import { Link as RouterLink, useParams } from "react-router";
import {
  CAN_DECIDE_MEMBERSHIP,
  CAN_DOWNLOAD_CERTIFICATES,
  CAN_ISSUE_ACTIVATION_CODES,
  satisfies,
} from "../auth/access/roles";
import { useAuth } from "../auth/hooks/useAuth";
import { AppShell } from "../shell/AppShell";
import { PageTitle } from "../shell/PageTitle";
import { CertificateAction, LoadError, Loading, MembershipDetails } from "./components";
import { BoardActions } from "./MemberActions";
import { useMemberApi } from "./MemberApiContext";
import { useRemote } from "./useRemote";

export function MemberDetailPage() {
  const { memberId = "" } = useParams();
  const { claims } = useAuth();
  const api = useMemberApi();
  const load = useCallback(() => api.getMember(memberId), [api, memberId]);
  const { data: member, error, reload } = useRemote(load);
  const [done, setDone] = useState<string>();

  return (
    <AppShell>
      <BackLink component={RouterLink} to="/members">
        Volver a socios
      </BackLink>
      <Box sx={{ mt: 2 }}>
        <PageTitle title="Registro del socio" />
      </Box>
      <Stack spacing={2} sx={{ maxWidth: 720 }}>
        {done && <NoticeBanner tone="success">{done}</NoticeBanner>}
        {error ? <LoadError error={error} onRetry={reload} /> : null}
        {!member && !error && <Loading label="Cargando el registro…" />}
        {member && (
          <>
            <MembershipDetails member={member} />
            {member.status === "ACTIVE" && satisfies(claims, CAN_ISSUE_ACTIVATION_CODES) && (
              <SurfaceCard>
                <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
                  <Typography variant="h3" component="h2">
                    Acceso del socio
                  </Typography>
                  <Button
                    variant="contained"
                    component={RouterLink}
                    to="/activation-codes/new"
                    state={{ memberNumber: member.memberNumber }}
                  >
                    Emitir código de activación
                  </Button>
                </Stack>
              </SurfaceCard>
            )}
            {member.certificateNumber !== undefined &&
              satisfies(claims, CAN_DOWNLOAD_CERTIFICATES) && (
                <SurfaceCard>
                  <CertificateAction memberId={member.memberId} />
                </SurfaceCard>
              )}
            {satisfies(claims, CAN_DECIDE_MEMBERSHIP) && (
              <BoardActions
                member={member}
                onDone={(message) => {
                  setDone(message);
                  reload();
                }}
              />
            )}
          </>
        )}
      </Stack>
    </AppShell>
  );
}
