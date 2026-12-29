import { Box, Typography } from "@mui/material";
import type { Member } from "@solidariaplus/member-api";
import { formatCents } from "@solidariaplus/savings-api";
import { PURPOSE_LABELS } from "@solidariaplus/teller-api";
import { ConfirmDialog } from "@solidariaplus/ui";
import { operationItems, operationTotal, type Operation } from "./operation";

export function ConfirmOperation({
  operation,
  member,
  pending,
  onConfirm,
  onCancel,
}: {
  readonly operation: Operation;
  readonly member: Member;
  readonly pending: boolean;
  onConfirm(): void;
  onCancel(): void;
}) {
  const total = operationTotal(operation);
  const paying = operation.kind === "withdrawal";
  const verb = paying ? "Entregar" : "Cobrar";
  return (
    <ConfirmDialog
      open
      title={`¿${verb} ${total}?`}
      confirmLabel={`${verb} ${total}`}
      pending={pending}
      onConfirm={onConfirm}
      onCancel={onCancel}
    >
      <Typography variant="body2">Socio {member.memberNumber}</Typography>
      {operationItems(operation).map((item) => (
        <Box key={item.purpose} sx={{ display: "flex", justifyContent: "space-between", gap: 2 }}>
          <span>{PURPOSE_LABELS[item.purpose]}</span>
          <strong>{formatCents(item.amount)}</strong>
        </Box>
      ))}
    </ConfirmDialog>
  );
}
