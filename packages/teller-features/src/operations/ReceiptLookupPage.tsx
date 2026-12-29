import { Box, Button, Stack } from "@mui/material";
import { PageTitle } from "@solidariaplus/app-features";
import { TellerApiError, tellerErrorMessage, type Receipt } from "@solidariaplus/teller-api";
import { FormField, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState, type FormEvent } from "react";
import { useTellerApis } from "../TellerContext";
import { VerifiedReceipt } from "../VerifiedReceipt";

const FOLIO = /^\d{3}-\d{6,}$/;

export function ReceiptLookupPage() {
  const { tellerApi } = useTellerApis();
  const [folio, setFolio] = useState("");
  const [problem, setProblem] = useState<string>();
  const [failure, setFailure] = useState<string>();
  const [receipt, setReceipt] = useState<Receipt>();
  const [pending, setPending] = useState(false);

  const search = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const asked = folio.trim();
    setFailure(undefined);
    setReceipt(undefined);
    setProblem(FOLIO.test(asked) ? undefined : "Escribe el folio como 001-000008.");
    if (!FOLIO.test(asked)) return;
    setPending(true);
    try {
      setReceipt(await tellerApi.getReceipt(asked));
    } catch (error) {
      setFailure(
        error instanceof TellerApiError && error.code === "NOT_FOUND"
          ? "No encontramos ese comprobante."
          : tellerErrorMessage(error),
      );
    } finally {
      setPending(false);
    }
  };

  return (
    <Box sx={{ maxWidth: 480 }}>
      <PageTitle title="Comprobantes" description="Consulta un comprobante por su folio." />
      <Stack spacing={2}>
        <SurfaceCard>
          <Box
            component="form"
            noValidate
            onSubmit={(event: FormEvent<HTMLFormElement>) => void search(event)}
            sx={{ display: "flex", gap: 1, alignItems: "flex-start" }}
          >
            <FormField
              label="Folio"
              value={folio}
              autoComplete="off"
              errorText={problem}
              onChange={(event) => setFolio(event.target.value)}
            />
            <Button
              type="submit"
              variant="contained"
              loading={pending}
              sx={{ mt: 3.5, flexShrink: 0 }}
            >
              Buscar
            </Button>
          </Box>
        </SurfaceCard>
        {failure && <NoticeBanner tone="error">{failure}</NoticeBanner>}
        {receipt && <VerifiedReceipt key={receipt.transactionId} receipt={receipt} />}
      </Stack>
    </Box>
  );
}
