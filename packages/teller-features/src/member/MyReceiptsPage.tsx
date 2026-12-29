import {
  Box,
  Button,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { formatDate, PageTitle } from "@solidariaplus/app-features";
import { operationLabel, type Receipt } from "@solidariaplus/teller-api";
import { LoadingBlock, SurfaceCard } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { useCallback, useState } from "react";
import { ErrorNotice } from "../ErrorNotice";
import { signedTotal } from "../money";
import { ROW_HOVER } from "../tableStyles";
import { VerifiedReceipt } from "../VerifiedReceipt";
import { useTellerApis } from "../TellerContext";
import { usePaged } from "../usePaged";

export function MyReceiptsPage() {
  const { tellerApi } = useTellerApis();
  const load = useCallback((after?: string) => tellerApi.listMyReceipts(after), [tellerApi]);
  const receipts = usePaged(load);
  const [chosen, setChosen] = useState<string>();
  const selected =
    receipts.items?.find((receipt) => receipt.transactionId === chosen) ?? receipts.items?.[0];

  return (
    <>
      <PageTitle
        title="Mis comprobantes"
        description="Lo que has depositado, pagado y retirado en ventanilla."
      />
      {receipts.error !== undefined && !receipts.items && (
        <ErrorNotice error={receipts.error} onRetry={receipts.reload} />
      )}
      {receipts.loading && !receipts.items && (
        <LoadingBlock label="Cargando tus comprobantes" height={280} />
      )}
      {receipts.items?.length === 0 && (
        <SurfaceCard>
          <Typography color="text.secondary">Aún no tienes comprobantes.</Typography>
        </SurfaceCard>
      )}
      {selected && receipts.items && (
        <Box
          sx={{
            display: "grid",
            gap: 3,
            alignItems: "start",
            gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "minmax(0,1.4fr) minmax(0,1fr)" },
          }}
        >
          <Stack spacing={2}>
            <SurfaceCard>
              <ReceiptTable
                receipts={receipts.items}
                selected={selected.transactionId}
                onSelect={setChosen}
              />
            </SurfaceCard>
            {receipts.error !== undefined && (
              <ErrorNotice error={receipts.error} onRetry={receipts.loadMore} />
            )}
            {receipts.hasMore && (
              <Button
                variant="outlined"
                onClick={receipts.loadMore}
                loading={receipts.loading}
                sx={{ alignSelf: "flex-start" }}
              >
                Ver más
              </Button>
            )}
          </Stack>
          <VerifiedReceipt key={selected.transactionId} receipt={selected} />
        </Box>
      )}
    </>
  );
}

/** A phone shows the folio in the receipt below, so that the amount fits. */
const WIDE_ONLY = { display: { xs: "none", sm: "table-cell" }, whiteSpace: "nowrap" };

function ReceiptTable({
  receipts,
  selected,
  onSelect,
}: {
  readonly receipts: readonly Receipt[];
  readonly selected: string;
  readonly onSelect: (transactionId: string) => void;
}) {
  return (
    <TableContainer>
      <Table
        size="small"
        aria-label="Mis comprobantes"
        sx={{ "& .MuiTableCell-root": { px: { xs: 0.75, sm: 2 } } }}
      >
        <TableHead>
          <TableRow>
            <TableCell>Fecha</TableCell>
            <TableCell>Operación</TableCell>
            <TableCell sx={WIDE_ONLY}>Folio</TableCell>
            <TableCell align="right">Valor</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {receipts.map((receipt) => (
            // The button keeps the row reachable by keyboard; its click reaches the row.
            <TableRow
              key={receipt.transactionId}
              selected={receipt.transactionId === selected}
              onClick={() => onSelect(receipt.transactionId)}
              sx={{ cursor: "pointer", ...ROW_HOVER }}
            >
              <TableCell>{formatDate(receipt.recordedAt)}</TableCell>
              <TableCell>
                <Button
                  variant="text"
                  aria-pressed={receipt.transactionId === selected}
                  // Reads as the date and the folio beside it.
                  sx={{
                    px: 0,
                    minWidth: 0,
                    justifyContent: "flex-start",
                    textAlign: "left",
                    color: "inherit",
                    font: "inherit",
                  }}
                >
                  {operationLabel(receipt)}
                </Button>
              </TableCell>
              <TableCell sx={WIDE_ONLY}>{receipt.folio}</TableCell>
              <TableCell
                align="right"
                sx={{
                  fontVariantNumeric: "tabular-nums",
                  fontWeight: 600,
                  color: signedTotal(receipt).startsWith("−") ? colors.text : colors.success,
                }}
              >
                {signedTotal(receipt)}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
