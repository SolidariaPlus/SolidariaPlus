import { Button, Typography } from "@mui/material";
import { useRemote } from "@solidariaplus/app-features";
import type { Receipt } from "@solidariaplus/teller-api";
import { NoticeBanner } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { useCallback } from "react";
import { ReceiptCard } from "./ReceiptCard";
import { useTellerApis } from "./TellerContext";

/** A receipt checked against the records of the association. */
export function VerifiedReceipt({ receipt }: { readonly receipt: Receipt }) {
  const { tellerApi } = useTellerApis();
  const { folio, total, verificationCode } = receipt;
  const verify = useCallback(
    async () =>
      folio && verificationCode
        ? tellerApi.verifyReceipt(folio, total, verificationCode)
        : undefined,
    [tellerApi, folio, total, verificationCode],
  );
  const { data: genuine } = useRemote(verify);
  return (
    <ReceiptCard receipt={receipt}>
      {genuine === true && (
        <Typography variant="body2" sx={{ color: colors.success, fontWeight: 600 }}>
          ✓ Verificado con la asociación
        </Typography>
      )}
      {genuine === false && (
        <NoticeBanner tone="error">
          Este comprobante no coincide con los registros de la asociación.
        </NoticeBanner>
      )}
      <Button variant="outlined" onClick={() => window.print()} sx={{ alignSelf: "flex-start" }}>
        Imprimir
      </Button>
    </ReceiptCard>
  );
}
