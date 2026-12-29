import { Box, Button } from "@mui/material";
import type { Receipt } from "@solidariaplus/teller-api";
import { ReceiptCard } from "../ReceiptCard";

export function ReceiptResult({ receipt, onNext }: { readonly receipt: Receipt; onNext(): void }) {
  return (
    <Box sx={{ maxWidth: 480 }}>
      <ReceiptCard receipt={receipt}>
        <Box sx={{ display: "flex", flexWrap: "wrap", gap: 1.5 }}>
          <Button variant="contained" onClick={onNext} autoFocus>
            Siguiente socio
          </Button>
          <Button variant="outlined" onClick={() => window.print()}>
            Imprimir
          </Button>
        </Box>
      </ReceiptCard>
    </Box>
  );
}
