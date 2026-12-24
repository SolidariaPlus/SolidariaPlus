import { Box, Stack, Typography } from "@mui/material";
import { formatCents, formatDate } from "@solidariaplus/app-features";
import type { AccountStatus, SavingsAccount } from "@solidariaplus/savings-api";
import { colors, radii } from "@solidariaplus/ui/tokens";
import type { ReactNode } from "react";

const STATUS_LABELS: Readonly<Record<AccountStatus, string>> = {
  PENDING: "Pendiente de activación",
  ACTIVE: "Activa",
  FROZEN: "Congelada",
  CLOSED: "Cerrada",
};

function Figure({ term, value }: { readonly term: string; readonly value: string }) {
  return (
    <Box>
      <Typography component="dt" variant="body2" sx={{ color: colors.onNavyMuted }}>
        {term}
      </Typography>
      <Typography component="dd" variant="h2" sx={{ m: 0, fontVariantNumeric: "tabular-nums" }}>
        {value}
      </Typography>
    </Box>
  );
}

/** The position of an account: what can be withdrawn, and how much of the balance is held. */
export function BalancePanel({
  account,
  action,
  updating = false,
}: {
  readonly account: SavingsAccount;
  readonly action?: ReactNode;
  readonly updating?: boolean;
}) {
  const money = (cents: number) => formatCents(cents, account.currencyCode);
  const heldShare = account.balance > 0 ? account.heldBalance / account.balance : 0;

  return (
    <Box
      component="section"
      aria-label="Saldo de la cuenta"
      aria-busy={updating}
      sx={{
        borderRadius: `${radii.card}px`,
        bgcolor: colors.navy,
        color: colors.onNavy,
        p: { xs: 2.5, sm: 4 },
      }}
    >
      <Stack spacing={2.5}>
        <Box>
          <Typography variant="body2" sx={{ color: colors.onNavyMuted }}>
            Saldo disponible
          </Typography>
          <Typography
            component="p"
            variant="h1"
            sx={{
              fontSize: { xs: 36, sm: 48 },
              fontVariantNumeric: "tabular-nums",
              overflowWrap: "anywhere",
            }}
          >
            {money(account.availableBalance)}
          </Typography>
        </Box>
        {account.heldBalance > 0 && (
          <Box>
            <Box aria-hidden sx={{ display: "flex", gap: "2px", height: 10, maxWidth: 480, mb: 1 }}>
              <Box sx={{ flexGrow: 1 - heldShare, bgcolor: colors.navyAccent, borderRadius: 1 }} />
              <Box
                sx={{
                  width: `${heldShare * 100}%`,
                  minWidth: 6,
                  borderRadius: 1,
                  border: `1px solid ${colors.navyAccent}`,
                }}
              />
            </Box>
            <Typography variant="body2" sx={{ color: colors.onNavyMuted, maxWidth: 480 }}>
              El monto retenido sigue en la cuenta, pero no se puede retirar.
            </Typography>
          </Box>
        )}
        <Box component="dl" sx={{ m: 0, display: "flex", flexWrap: "wrap", gap: 4 }}>
          <Figure term="Saldo en la cuenta" value={money(account.balance)} />
          <Figure term="Retenido" value={money(account.heldBalance)} />
        </Box>
        <Typography variant="body2" sx={{ color: colors.onNavyMuted }}>
          Cuenta {STATUS_LABELS[account.status].toLowerCase()}, terminada en{" "}
          {account.accountId.slice(-6).toUpperCase()}, abierta el {formatDate(account.openedAt)}.
          {updating && " Actualizando…"}
        </Typography>
        {action && <Box>{action}</Box>}
      </Stack>
    </Box>
  );
}
