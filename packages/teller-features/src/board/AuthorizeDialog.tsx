import { Box, Typography } from "@mui/material";
import { formatCents } from "@solidariaplus/savings-api";
import {
  PURPOSE_LABELS,
  tellerErrorMessage,
  type TellerTransaction,
} from "@solidariaplus/teller-api";
import { ConfirmDialog, NoticeBanner } from "@solidariaplus/ui";
import { useState } from "react";
import { useTellerApis } from "../TellerContext";

export function AuthorizeDialog({
  row: { receipt, reversal },
  onClose,
}: {
  readonly row: TellerTransaction;
  /** Also after a failed attempt: the list has to be read again. */
  onClose(): void;
}) {
  const { tellerApi } = useTellerApis();
  const [pending, setPending] = useState(false);
  const [failure, setFailure] = useState<unknown>();

  const authorize = async () => {
    if (!reversal) return;
    setPending(true);
    setFailure(undefined);
    try {
      await tellerApi.authorizeReversal(reversal.reversalId);
      onClose();
    } catch (error) {
      setFailure(error);
      setPending(false);
    }
  };

  return (
    <ConfirmDialog
      open
      title="¿Autorizar el reverso?"
      confirmLabel="Autorizar reverso"
      pending={pending}
      onConfirm={() => void authorize()}
      onCancel={onClose}
    >
      {failure !== undefined && (
        <NoticeBanner tone="error">{tellerErrorMessage(failure)}</NoticeBanner>
      )}
      <Typography variant="body2">
        Comprobante {receipt.folio} · Motivo: {reversal?.reason}
      </Typography>
      {receipt.items.map((item, index) => (
        <Box key={index} sx={{ display: "flex", justifyContent: "space-between", gap: 2 }}>
          <span>{PURPOSE_LABELS[item.purpose]}</span>
          <strong>{formatCents(item.amount)}</strong>
        </Box>
      ))}
      <NoticeBanner tone="warning">
        Se registrará la operación contraria. No se puede deshacer.
      </NoticeBanner>
    </ConfirmDialog>
  );
}
