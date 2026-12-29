import { Box, Checkbox, FormControlLabel, OutlinedInput, Stack, Typography } from "@mui/material";
import { useRemote } from "@solidariaplus/app-features";
import { FormField, LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { useCallback, useState, type ReactNode } from "react";
import { useTellerApis } from "../TellerContext";
import { CashSummary } from "./CashSummary";
import { itemsOf, linesFrom, MANUAL_LINES, SAVINGS_LINE, totalOf, type Line } from "./collection";
import type { Draft } from "./operation";

export interface OperationFormProps {
  readonly memberId: string;
  /** Tabs that choose the operation, drawn over the fields. */
  readonly tabs: ReactNode;
  onReview(draft: Draft): void;
}

export function DepositForm({ memberId, tabs, onReview }: OperationFormProps) {
  const [amount, setAmount] = useState("");
  const items = itemsOf([{ ...SAVINGS_LINE, selected: true, amount }]);
  return (
    <FormCards tabs={tabs} items={items} memberId={memberId} kind="deposit" onReview={onReview}>
      <FormField
        label="Valor a depositar"
        value={amount}
        autoComplete="off"
        onChange={(event) => setAmount(event.target.value)}
        inputProps={{ inputMode: "decimal" }}
      />
    </FormCards>
  );
}

export function CollectionForm({ memberId, tabs, onReview }: OperationFormProps) {
  const { tellerApi } = useTellerApis();
  const load = useCallback(() => tellerApi.getOutstandingDues(memberId), [tellerApi, memberId]);
  const { data, error } = useRemote(load);
  // Undefined until the teller changes something: the dues are the starting point.
  const [edited, setEdited] = useState<readonly Line[]>();
  const loaded = data ? linesFrom(data) : error ? MANUAL_LINES : undefined;
  const lines = edited ?? (loaded && [...loaded, SAVINGS_LINE]);

  const change = (key: string, patch: Partial<Line>) =>
    setEdited(lines?.map((line) => (line.key === key ? { ...line, ...patch } : line)));

  return (
    <FormCards
      tabs={tabs}
      items={lines && itemsOf(lines)}
      memberId={memberId}
      kind="collection"
      onReview={onReview}
    >
      {error !== undefined && (
        <NoticeBanner tone="warning">
          No pudimos consultar las cuotas. Escribe los montos.
        </NoticeBanner>
      )}
      {data?.dues.length === 0 && (
        <Typography color="text.secondary">No tiene cuotas pendientes.</Typography>
      )}
      {!lines && <LoadingBlock label="Consultando las cuotas…" height={160} />}
      {lines?.map((line) => (
        <Box
          key={line.key}
          sx={{
            display: "grid",
            gridTemplateColumns: "minmax(0,1fr) 120px",
            gap: 1,
            alignItems: "center",
            pb: 1.5,
            borderBottom: `1px solid ${colors.borderSubtle}`,
          }}
        >
          <FormControlLabel
            control={
              <Checkbox
                checked={line.selected}
                onChange={(event) => change(line.key, { selected: event.target.checked })}
              />
            }
            label={
              <Box>
                <Typography variant="body2" sx={{ fontWeight: 600 }}>
                  {line.label}
                </Typography>
                <Typography
                  variant="body2"
                  sx={{ color: line.overdue ? colors.warning : colors.textMuted }}
                >
                  {line.detail}
                </Typography>
              </Box>
            }
          />
          <OutlinedInput
            size="small"
            value={line.amount}
            onChange={(event) =>
              change(line.key, { amount: event.target.value, selected: event.target.value !== "" })
            }
            inputProps={{
              "aria-label": `A cobrar: ${line.label}`,
              inputMode: "decimal",
              style: { textAlign: "right" },
            }}
          />
        </Box>
      ))}
    </FormCards>
  );
}

/** The fields under the tabs, and beside them the total with the cash received. */
function FormCards({
  tabs,
  items,
  memberId,
  kind,
  onReview,
  children,
}: OperationFormProps & {
  readonly items: ReturnType<typeof itemsOf>;
  readonly kind: "deposit" | "collection";
  readonly children: ReactNode;
}) {
  return (
    <>
      <Box sx={{ gridColumn: { md: 1 } }}>
        <SurfaceCard>
          <Stack spacing={2}>
            {tabs}
            {children}
          </Stack>
        </SurfaceCard>
      </Box>
      <Box sx={{ gridColumn: { md: 2 }, gridRow: { md: "1 / span 2" } }}>
        <CashSummary
          total={items && totalOf(items)}
          onReview={(cashReceived) => {
            if (items) onReview({ kind, input: { memberId, cashReceived, items } });
          }}
        />
      </Box>
    </>
  );
}
