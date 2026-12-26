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
import { useRemote } from "@solidariaplus/app-features";
import {
  businessToday,
  dueTitle,
  formatCents,
  formatDay,
  type ArrearsStatus,
  type Due,
  type MemberDues,
} from "@solidariaplus/contributions-api";
import { LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { ContributionsError } from "./components";

/** RF-04-10: the flag of MS-04, which already counts the grace days. */
export function ArrearsNotice({ arrears }: { readonly arrears: ArrearsStatus }) {
  if (!arrears.inArrears) return null;
  const count = arrears.overdueDuesCount;
  return (
    <NoticeBanner tone="warning" title="En mora">
      {count === 1 ? "1 cuota vencida" : `${count} cuotas vencidas`} por{" "}
      {formatCents(arrears.overdueAmount)}
      {arrears.since ? `, en mora desde el ${formatDay(arrears.since)}` : ""}.
    </NoticeBanner>
  );
}

function DueRow({ due, today }: { readonly due: Due; readonly today: string }) {
  const passed = due.dueDate < today;
  return (
    <TableRow hover>
      <TableCell>
        <Typography variant="body2" sx={{ fontWeight: 600 }}>
          {dueTitle(due)}
        </Typography>
        <Typography
          variant="caption"
          component="p"
          sx={{ color: passed ? colors.warning : undefined }}
        >
          {passed ? "Venció" : "Vence"} el {formatDay(due.dueDate)}
          {due.minutesDate ? `. Acta del ${formatDay(due.minutesDate)}` : ""}
        </Typography>
      </TableCell>
      <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
        {formatCents(due.amount)}
      </TableCell>
      <TableCell align="right" sx={{ whiteSpace: "nowrap", fontWeight: 600 }}>
        {formatCents(due.outstanding)}
      </TableCell>
    </TableRow>
  );
}

function DuesTable({ dues }: { readonly dues: MemberDues }) {
  const today = businessToday();
  return (
    <TableContainer>
      <Table
        size="small"
        aria-label="Cuotas pendientes"
        sx={{ fontVariantNumeric: "tabular-nums", "& td, & th": { px: { xs: 1, sm: 2 } } }}
      >
        <TableHead>
          <TableRow>
            <TableCell>Cuota</TableCell>
            <TableCell align="right">Monto</TableCell>
            <TableCell align="right">Pendiente</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {dues.dues.map((due) => (
            <DueRow key={due.dueId} due={due} today={today} />
          ))}
          <TableRow sx={{ bgcolor: colors.surfaceMuted }}>
            <TableCell component="th" scope="row" colSpan={2} sx={{ fontWeight: 600 }}>
              Total pendiente
            </TableCell>
            <TableCell align="right" sx={{ fontWeight: 700, whiteSpace: "nowrap" }}>
              {formatCents(dues.totalOutstanding)}
            </TableCell>
          </TableRow>
        </TableBody>
      </Table>
    </TableContainer>
  );
}

/** RF-04-11 and 12: the unpaid dues of one member, oldest first, as payments settle them. */
export function DuesView({
  load,
  cacheKey,
}: {
  readonly load: () => Promise<MemberDues>;
  readonly cacheKey: string;
}) {
  const { data, error, loading, reload } = useRemote(load, cacheKey);

  if (error) return <ContributionsError error={error} onRetry={reload} />;
  if (!data) return <LoadingBlock label="Consultando las cuotas…" height={320} />;

  return (
    <Stack spacing={2}>
      <ArrearsNotice arrears={data.arrears} />
      <SurfaceCard>
        <Stack spacing={2} sx={{ alignItems: "flex-start" }} aria-busy={loading}>
          {data.dues.length === 0 ? (
            <Box>
              <Typography variant="h3" component="h2">
                Sin cuotas pendientes
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Todo lo emitido hasta hoy está pagado.
              </Typography>
            </Box>
          ) : (
            <Box sx={{ alignSelf: "stretch" }}>
              <DuesTable dues={data} />
            </Box>
          )}
          <Button variant="outlined" onClick={reload} loading={loading}>
            Actualizar
          </Button>
        </Stack>
      </SurfaceCard>
    </Stack>
  );
}
