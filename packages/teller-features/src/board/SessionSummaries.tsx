import { Box, Typography } from "@mui/material";
import { useRemote } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/savings-api";
import { LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useCallback } from "react";
import { ErrorNotice } from "../ErrorNotice";
import { useTellerApis } from "../TellerContext";

export function SessionSummaries({ sessionIds }: { readonly sessionIds: readonly string[] }) {
  return (
    <Box
      sx={{
        display: "grid",
        gap: 2,
        gridTemplateColumns: {
          xs: "minmax(0, 1fr)",
          sm: "repeat(2, minmax(0, 1fr))",
          lg: "repeat(3, 1fr)",
        },
      }}
    >
      {sessionIds.map((sessionId) => (
        <SessionCard key={sessionId} sessionId={sessionId} />
      ))}
    </Box>
  );
}

function SessionCard({ sessionId }: { readonly sessionId: string }) {
  const { tellerApi } = useTellerApis();
  const load = useCallback(
    () => tellerApi.getSessionCashSummary(sessionId),
    [tellerApi, sessionId],
  );
  const { data, error, reload } = useRemote(load);
  const name = `Sesión …${sessionId.slice(-4)}`;

  return (
    <Box component="section" aria-label={name}>
      <SurfaceCard>
        <Typography variant="h3" component="h3" sx={{ mb: 1 }}>
          {name}
        </Typography>
        {error !== undefined && <ErrorNotice error={error} onRetry={reload} />}
        {!data && error === undefined && <LoadingBlock label="Consultando la caja…" height={96} />}
        {data && (
          <>
            <Box
              component="dl"
              sx={{ m: 0, display: "grid", gridTemplateColumns: "1fr auto", rowGap: 0.5 }}
            >
              {[
                ["Recibido", formatCents(data.received)],
                ["Pagado", formatCents(data.paidOut)],
                ["Reversado", formatCents(data.reversed)],
                ["Neto", formatCents(data.net)],
                ["Operaciones", String(data.transactions)],
              ].map(([term, value]) => (
                <Box key={term} sx={{ display: "contents" }}>
                  <Typography component="dt" variant="body2" color="text.secondary">
                    {term}
                  </Typography>
                  <Typography
                    component="dd"
                    variant="body2"
                    sx={{ m: 0, fontWeight: 600, fontVariantNumeric: "tabular-nums" }}
                  >
                    {value}
                  </Typography>
                </Box>
              ))}
            </Box>
            {data.unresolved > 0 && (
              <Box sx={{ mt: 1.5 }}>
                <NoticeBanner tone="warning">
                  {data.unresolved === 1
                    ? "1 operación sin resolver"
                    : `${data.unresolved} operaciones sin resolver`}
                </NoticeBanner>
              </Box>
            )}
          </>
        )}
      </SurfaceCard>
    </Box>
  );
}
