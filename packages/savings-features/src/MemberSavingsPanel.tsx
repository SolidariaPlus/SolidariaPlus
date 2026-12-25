import { Box, Button, Stack, Typography } from "@mui/material";
import { useRemote } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/savings-api";
import type { MemberPanelProps } from "@solidariaplus/members-features";
import { LoadingBlock, SurfaceCard } from "@solidariaplus/ui";
import { useCallback } from "react";
import { Link as RouterLink } from "react-router";
import { isMissingAccount, SavingsError } from "./components";
import { useSavingsApis } from "./SavingsContext";

/** RF-03-01: the savings account of an admitted member, inside their register page. */
export function MemberSavingsPanel({ memberId }: MemberPanelProps) {
  const { savingsApi } = useSavingsApis();
  const load = useCallback(() => savingsApi.getAccountByMember(memberId), [savingsApi, memberId]);
  const { data, error, reload } = useRemote(load, `savings:account:${memberId}`);

  if (error && !isMissingAccount(error)) return <SavingsError error={error} onRetry={reload} />;
  if (!data && !error) return <LoadingBlock label="Consultando la cuenta…" height={150} />;

  return (
    <SurfaceCard>
      <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
        <Typography variant="h3" component="h2">
          Cuenta de ahorros
        </Typography>
        {data && !error ? (
          <>
            <Box>
              <Typography variant="body2" color="text.secondary">
                Saldo disponible
              </Typography>
              <Typography variant="h2" component="p" sx={{ fontVariantNumeric: "tabular-nums" }}>
                {formatCents(data.availableBalance, data.currencyCode)}
              </Typography>
            </Box>
            <Button component={RouterLink} to={`/members/${memberId}/savings`} variant="contained">
              Ver cuenta y movimientos
            </Button>
          </>
        ) : (
          <>
            <Typography variant="body2" color="text.secondary">
              La cuenta aún no está abierta. Se crea unos segundos después de la admisión.
            </Typography>
            <Button variant="outlined" onClick={reload}>
              Volver a consultar
            </Button>
          </>
        )}
      </Stack>
    </SurfaceCard>
  );
}
