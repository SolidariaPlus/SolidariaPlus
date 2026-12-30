import { memberErrorMessage } from "@solidariaplus/member-api";
import {
  businessDate,
  presetPeriods,
  runningBalances,
  STATEMENT_MOVEMENT_LIMIT,
  type StatementRow,
} from "@solidariaplus/savings-api";
import { useCallback, useState } from "react";
import { RefreshControl, SectionList, StyleSheet, View } from "react-native";
import { formatBusinessDate } from "../member/labels";
import { useMemberApi } from "../member/MemberApiContext";
import { NotInsured, RestrictionNotice, SavingsFailure } from "../savings/AccountNotices";
import { BalanceCard } from "../savings/BalanceCard";
import { useBalanceVisibility } from "../savings/BalanceVisibility";
import { MovementRow } from "../savings/MovementRow";
import { MovementSheet } from "../savings/MovementSheet";
import { PeriodSelector, type SelectedPeriod } from "../savings/PeriodSelector";
import { useAccount, useStatement } from "../savings/useAccount";
import { useRemote } from "../shared/useRemote";
import { WithdrawButton } from "../teller/WithdrawButton";
import { AppText } from "../ui/AppText";
import { Notice } from "../ui/Notice";
import { ScreenHeader } from "../ui/ScreenHeader";
import { Skeleton } from "../ui/Skeleton";
import { column, colors, fonts, space } from "../ui/theme";

/** Newest first, grouped by business day. */
function byDay(rows: readonly StatementRow[]) {
  const sections: { day: string; data: StatementRow[] }[] = [];
  for (const row of [...rows].reverse()) {
    const day = businessDate(row.movement.recordedAt);
    const last = sections.at(-1);
    if (last?.day === day) last.data.push(row);
    else sections.push({ day, data: [row] });
  }
  return sections;
}

function BalanceLine({
  label,
  cents,
  currencyCode,
}: {
  readonly label: string;
  readonly cents: number;
  readonly currencyCode: string;
}) {
  const value = useBalanceVisibility().amount(cents, currencyCode);
  return (
    <View accessible accessibilityLabel={`${label}: ${value.spoken}`} style={styles.balanceLine}>
      <AppText style={styles.balanceLabel}>{label}</AppText>
      <AppText style={styles.balanceValue}>{value.text}</AppText>
    </View>
  );
}

export function SavingsScreen() {
  const memberApi = useMemberApi();
  const loadMember = useCallback(() => memberApi.getMyMembership(), [memberApi]);
  const member = useRemote(loadMember);
  const account = useAccount();
  const [period, setPeriod] = useState<SelectedPeriod>(() => {
    const [current] = presetPeriods();
    return { custom: false, from: current.from, to: current.to };
  });
  const statement = useStatement(account.data?.accountId, period);
  const [selected, setSelected] = useState<StatementRow>();

  const currencyCode = account.data?.currencyCode ?? "USD";
  const data = statement.data;
  const sections = data ? byDay(runningBalances(data)) : [];

  const refresh = () => {
    member.reload();
    account.reload();
    statement.reload();
  };

  return (
    <View style={styles.screen}>
      <ScreenHeader title="Ahorros" />
      <SectionList
        testID="savings-list"
        contentContainerStyle={column}
        sections={sections}
        keyExtractor={(row) => row.movement.movementId}
        stickySectionHeadersEnabled={false}
        refreshControl={
          <RefreshControl
            refreshing={account.loading && account.data !== undefined}
            onRefresh={refresh}
            colors={[colors.primary]}
          />
        }
        renderSectionHeader={({ section }) => (
          <AppText variant="label" accessibilityRole="header" style={styles.day}>
            {formatBusinessDate(section.day)}
          </AppText>
        )}
        renderItem={({ item }) => (
          <MovementRow row={item} currencyCode={currencyCode} onPress={() => setSelected(item)} />
        )}
        ListHeaderComponent={
          <View style={styles.block}>
            <RestrictionNotice member={member.data} />
            {member.error !== undefined && (
              <Notice tone="warning">{memberErrorMessage(member.error)}</Notice>
            )}
            {account.error !== undefined && (
              <SavingsFailure error={account.error} onRetry={account.reload} />
            )}
            {!account.data && account.error === undefined && (
              <Skeleton label="Consultando tu cuenta…" />
            )}
            {account.data && (
              <>
                <BalanceCard account={account.data} detailed />
                <WithdrawButton />
                <AppText variant="title">Estado de cuenta</AppText>
                <PeriodSelector period={period} onChange={setPeriod} />
                <AppText variant="caption" accessibilityLiveRegion="polite">
                  Del {formatBusinessDate(period.from)} al {formatBusinessDate(period.to)}.
                </AppText>
                {statement.error !== undefined && account.error === undefined && (
                  <SavingsFailure error={statement.error} onRetry={statement.reload} />
                )}
                {!data && statement.error === undefined && (
                  <Skeleton label="Cargando movimientos…" lines={5} />
                )}
                {data && (
                  <BalanceLine
                    label="Saldo final del periodo"
                    cents={data.closingBalance}
                    currencyCode={currencyCode}
                  />
                )}
                {data && sections.length === 0 && (
                  <AppText variant="label">
                    No hubo movimientos en este periodo. Prueba con otras fechas.
                  </AppText>
                )}
              </>
            )}
          </View>
        }
        ListFooterComponent={
          <View style={styles.block}>
            {data && (
              <BalanceLine
                label="Saldo inicial del periodo"
                cents={data.openingBalance}
                currencyCode={currencyCode}
              />
            )}
            {data && data.movements.length >= STATEMENT_MOVEMENT_LIMIT && (
              <Notice tone="warning">
                {`Se muestran los primeros ${STATEMENT_MOVEMENT_LIMIT} movimientos. Elige un periodo más corto para ver el resto.`}
              </Notice>
            )}
            <NotInsured />
          </View>
        }
      />
      <MovementSheet
        row={selected}
        currencyCode={currencyCode}
        onClose={() => setSelected(undefined)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  block: { padding: space.md, gap: space.md },
  day: { paddingHorizontal: space.md, paddingTop: space.md, paddingBottom: space.xs },
  balanceLine: {
    flexDirection: "row",
    flexWrap: "wrap",
    justifyContent: "space-between",
    gap: space.sm,
    paddingVertical: space.sm,
    borderTopWidth: 1,
    borderBottomWidth: 1,
    borderColor: colors.borderSubtle,
  },
  balanceLabel: { fontFamily: fonts.bodyMedium },
  balanceValue: { fontFamily: fonts.bodySemiBold, fontVariant: ["tabular-nums"] },
});
