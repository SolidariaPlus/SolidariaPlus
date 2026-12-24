import { Button, Stack, Typography } from "@mui/material";
import { formatCents } from "@solidariaplus/app-features";
import { savingsErrorMessage, type SavingsAccount } from "@solidariaplus/savings-api";
import { NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState } from "react";
import { useSavingsApis } from "./SavingsContext";

type Outcome =
  | { readonly tone: "success" | "warning"; readonly message: string }
  | { readonly tone: "error"; readonly message: string };

/** RF-03-12: the board rebuilds a balance from its movements and sees whether it matched. */
export function RebuildCard({
  account,
  memberId,
  onRebuilt,
}: {
  readonly account: SavingsAccount;
  readonly memberId: string;
  readonly onRebuilt: () => void;
}) {
  const { savingsApi } = useSavingsApis();
  const [pending, setPending] = useState(false);
  const [outcome, setOutcome] = useState<Outcome>();

  const rebuild = async () => {
    setOutcome(undefined);
    setPending(true);
    try {
      await savingsApi.rebuildAccount(account.accountId);
      const after = await savingsApi.getAccountByMember(memberId);
      const money = (cents: number) => formatCents(cents, after.currencyCode);
      setOutcome(
        after.balance === account.balance
          ? {
              tone: "success",
              message: `El saldo reconstruido coincide: ${money(after.balance)}.`,
            }
          : {
              tone: "warning",
              message: `El saldo cambió de ${money(account.balance)} a ${money(after.balance)}. Revisa los movimientos de la cuenta.`,
            },
      );
      onRebuilt();
    } catch (error) {
      setOutcome({ tone: "error", message: savingsErrorMessage(error) });
    } finally {
      setPending(false);
    }
  };

  return (
    <SurfaceCard>
      <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
        <Typography variant="h3" component="h2">
          Reconstrucción del saldo
        </Typography>
        <Typography variant="body2" color="text.secondary" sx={{ maxWidth: 560 }}>
          Vuelve a calcular el saldo a partir de todos los movimientos registrados y lo compara con
          el actual.
        </Typography>
        {outcome && <NoticeBanner tone={outcome.tone}>{outcome.message}</NoticeBanner>}
        <Button variant="outlined" loading={pending} onClick={() => void rebuild()}>
          Reconstruir saldo
        </Button>
      </Stack>
    </SurfaceCard>
  );
}
