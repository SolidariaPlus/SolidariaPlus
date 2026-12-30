import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Typography,
} from "@mui/material";
import { tellerErrorMessage, type TellerTransaction } from "@solidariaplus/teller-api";
import { FormField, NoticeBanner } from "@solidariaplus/ui";
import { useId, useState } from "react";
import { signedTotal } from "../money";
import { useTellerApis } from "../TellerContext";

export function ReversalRequestDialog({
  row: { receipt },
  onRequested,
  onClose,
}: {
  readonly row: TellerTransaction;
  onRequested(): void;
  onClose(): void;
}) {
  const { tellerApi } = useTellerApis();
  const titleId = useId();
  const [reason, setReason] = useState("");
  const [problem, setProblem] = useState<string>();
  const [failure, setFailure] = useState<unknown>();
  const [sending, setSending] = useState(false);

  const submit = async () => {
    const written = reason.trim();
    setProblem(written ? undefined : "Escribe el motivo.");
    if (!written) return;
    setSending(true);
    setFailure(undefined);
    try {
      await tellerApi.requestReversal(receipt.transactionId, written);
      onRequested();
    } catch (error) {
      setFailure(error);
      setSending(false);
    }
  };

  return (
    <Dialog
      open
      onClose={sending ? undefined : onClose}
      aria-labelledby={titleId}
      maxWidth="xs"
      fullWidth
    >
      <DialogTitle id={titleId}>Pedir reverso</DialogTitle>
      <DialogContent sx={{ display: "grid", gap: 2 }}>
        <Typography variant="body2" color="text.secondary">
          {receipt.folio} · {signedTotal(receipt)}. Lo autorizará alguien de la junta. Plazo: 24
          horas desde el registro.
        </Typography>
        {failure !== undefined && (
          <NoticeBanner tone="error">{tellerErrorMessage(failure)}</NoticeBanner>
        )}
        <FormField
          label="Motivo"
          value={reason}
          autoFocus
          multiline
          minRows={3}
          errorText={problem}
          onChange={(event) => setReason(event.target.value)}
        />
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2, gap: 1 }}>
        <Button variant="outlined" onClick={onClose} disabled={sending}>
          Cancelar
        </Button>
        <Button variant="contained" onClick={() => void submit()} loading={sending}>
          Enviar a la junta
        </Button>
      </DialogActions>
    </Dialog>
  );
}
