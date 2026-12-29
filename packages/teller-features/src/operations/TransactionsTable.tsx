import {
  Chip,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
} from "@mui/material";
import { formatTime } from "@solidariaplus/app-features";
import {
  operationLabel,
  REVERSAL_STATUS_LABELS,
  TRANSACTION_STATUS_LABELS,
  type TellerTransaction,
} from "@solidariaplus/teller-api";
import { colors } from "@solidariaplus/ui/tokens";
import type { ReactNode } from "react";
import { signedTotal } from "../money";
import { ROW_HOVER } from "../tableStyles";

export function TransactionsTable({
  rows,
  memberText,
  action,
}: {
  readonly rows: readonly TellerTransaction[];
  memberText(reference: string): string;
  action?(row: TellerTransaction): ReactNode;
}) {
  return (
    <TableContainer>
      <Table size="small" aria-label="Operaciones">
        <TableHead>
          <TableRow>
            <TableCell>Hora</TableCell>
            <TableCell>Folio</TableCell>
            <TableCell>Operación</TableCell>
            <TableCell>Socio</TableCell>
            <TableCell align="right">Valor</TableCell>
            <TableCell>Estado</TableCell>
            {action && <TableCell align="right">Acciones</TableCell>}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row) => {
            const { receipt, reversal } = row;
            return (
              // Only the till, which acts on a row, highlights it.
              <TableRow key={receipt.transactionId} sx={action ? ROW_HOVER : {}}>
                <TableCell>{formatTime(receipt.recordedAt)}</TableCell>
                <TableCell sx={{ whiteSpace: "nowrap" }}>{receipt.folio ?? "—"}</TableCell>
                <TableCell>{operationLabel(receipt)}</TableCell>
                <TableCell>{memberText(row.memberReference)}</TableCell>
                <TableCell align="right" sx={{ fontVariantNumeric: "tabular-nums" }}>
                  {signedTotal(receipt)}
                </TableCell>
                <TableCell>
                  <Chip
                    size="small"
                    sx={{ bgcolor: colors.surface, color: colors.text }}
                    label={
                      reversal
                        ? REVERSAL_STATUS_LABELS[reversal.status]
                        : TRANSACTION_STATUS_LABELS[receipt.status]
                    }
                  />
                </TableCell>
                {action && <TableCell align="right">{action(row)}</TableCell>}
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
