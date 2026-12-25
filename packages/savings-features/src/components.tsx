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
