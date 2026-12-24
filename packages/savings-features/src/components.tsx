import { Button, Stack } from "@mui/material";
import { savingsErrorMessage, SavingsApiError } from "@solidariaplus/savings-api";
import { NoticeBanner } from "@solidariaplus/ui";

export function SavingsError({
  error,
  onRetry,
}: {
  readonly error: unknown;
  readonly onRetry: () => void;
}) {
  return (
    <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
      <NoticeBanner tone="error">{savingsErrorMessage(error)}</NoticeBanner>
      <Button variant="outlined" onClick={onRetry}>
        Reintentar
      </Button>
    </Stack>
  );
}

export function isMissingAccount(error: unknown): boolean {
  return error instanceof SavingsApiError && error.code === "ACCOUNT_NOT_FOUND";
}

/** RN-02-15: every screen that shows money says that it is not insured. */
export const NOT_INSURED_NOTICE =
  "Los depósitos en esta caja no están cubiertos por el seguro de depósitos.";
