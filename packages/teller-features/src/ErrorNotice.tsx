import { Button, Stack } from "@mui/material";
import { tellerErrorMessage } from "@solidariaplus/teller-api";
import { NoticeBanner } from "@solidariaplus/ui";

export function ErrorNotice({
  error,
  onRetry,
}: {
  readonly error: unknown;
  readonly onRetry: () => void;
}) {
  return (
    <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
      <NoticeBanner tone="error">{tellerErrorMessage(error)}</NoticeBanner>
      <Button variant="outlined" onClick={onRetry}>
        Reintentar
      </Button>
    </Stack>
  );
}
