import { Button, Stack } from "@mui/material";
import { useRemote } from "@solidariaplus/app-features";
import { LoadingBlock, NoticeBanner } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { Link as RouterLink } from "react-router";
import { useOwnAccountLoaders } from "./AccountView";
import { BalancePanel } from "./BalancePanel";
import { NOT_INSURED_NOTICE } from "@solidariaplus/savings-api";
import { isMissingAccount, SavingsError } from "./components";

/** The balance is the first thing a member sees. */
export function MySavingsSection() {
  const { loadAccount } = useOwnAccountLoaders();
  const { data, error, loading, reload } = useRemote(loadAccount, "savings:account:me");

  if (isMissingAccount(error)) {
    return (
      <NoticeBanner tone="info">
        Tu cuenta de ahorros se abre cuando la Junta confirma tu admisión.
      </NoticeBanner>
    );
  }
  if (error) return <SavingsError error={error} onRetry={reload} />;
  if (!data) return <LoadingBlock label="Consultando tu saldo…" height={300} />;
  return (
    <Stack spacing={1}>
      <BalancePanel
        account={data}
        updating={loading}
        action={
          <Button
            component={RouterLink}
            to="/savings"
            variant="contained"
            sx={{
              bgcolor: colors.surface,
              color: colors.navy,
              "&:hover": { bgcolor: colors.onNavyMuted },
            }}
          >
            Ver estado de cuenta
          </Button>
        }
      />
      <NoticeBanner tone="neutral">{NOT_INSURED_NOTICE}</NoticeBanner>
    </Stack>
  );
}
