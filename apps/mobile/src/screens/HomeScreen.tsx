import { useNavigation } from "@react-navigation/native";
import { memberErrorMessage, type Member } from "@solidariaplus/member-api";
import {
  presetPeriods,
  runningBalances,
  type SavingsAccount,
  type StatementRow,
} from "@solidariaplus/savings-api";
import { useCallback, useState } from "react";
import { Pressable, RefreshControl, ScrollView, StyleSheet, View } from "react-native";
import { DuesSummaryCard } from "../dues/DuesSummaryCard";
import { useMyDues } from "../dues/useMyDues";
import { STATUS_LABELS } from "../member/labels";
import { useMemberApi } from "../member/MemberApiContext";
import { NotInsured, RestrictionNotice, SavingsFailure } from "../savings/AccountNotices";
import { BalanceCard } from "../savings/BalanceCard";
import { MovementRow } from "../savings/MovementRow";
import { MovementSheet } from "../savings/MovementSheet";
import { useAccount, useStatement } from "../savings/useAccount";
import { useRemote } from "../shared/useRemote";
import { LastReceipt, useLastReceipt } from "../teller/LastReceipt";
import { WithdrawButton } from "../teller/WithdrawButton";
import { AppText } from "../ui/AppText";
import { BrandLogo } from "../ui/BrandLogo";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { Notice } from "../ui/Notice";
import { ScreenHeader } from "../ui/ScreenHeader";
import { Skeleton } from "../ui/Skeleton";
import { column, colors, radii, space, TOUCH_TARGET } from "../ui/theme";
import type { TabNavigation } from "./tabs";

const RECENT = 3;

function RecentMovements({
  account,
  statement,
  accountFailed,
}: {
  /** The failure of the account is already on screen. */
  readonly accountFailed: boolean;
  readonly account: SavingsAccount;
  readonly statement: ReturnType<typeof useStatement>;
}) {
  const navigation = useNavigation<TabNavigation>();
  const [selected, setSelected] = useState<StatementRow>();
  const { data, error, reload } = statement;
  const rows = data ? runningBalances(data).slice(-RECENT).reverse() : [];

  return (
    <View style={styles.section}>
      <AppText variant="title">Movimientos recientes</AppText>
      {error !== undefined && !accountFailed && <SavingsFailure error={error} onRetry={reload} />}
      {!data && error === undefined && <Skeleton label="Cargando movimientos…" lines={3} />}
      {data && (
        <View style={styles.list}>
          {rows.map((row) => (
            <MovementRow
              key={row.movement.movementId}
              row={row}
              currencyCode={account.currencyCode}
              withDate
              onPress={() => setSelected(row)}
            />
          ))}
          {rows.length === 0 && (
            <AppText variant="label" style={styles.empty}>
              Sin movimientos este mes.
            </AppText>
          )}
        </View>
      )}
      <Button
        label="Ver estado de cuenta"
        variant="secondary"
        icon="format-list-bulleted"
        onPress={() => navigation.navigate("Ahorros")}
      />
      <MovementSheet
        row={selected}
        currencyCode={account.currencyCode}
        onClose={() => setSelected(undefined)}
      />
    </View>
  );
}

function MembershipRow({ member }: { readonly member: Member }) {
  const navigation = useNavigation<TabNavigation>();
  return (
    <Card>
      <Pressable
        accessibilityRole="button"
        accessibilityHint="Ver mi perfil"
        onPress={() => navigation.navigate("Perfil")}
        android_ripple={{ color: colors.infoBorder }}
        style={styles.member}
      >
        <Icon name="card-account-details-outline" color={colors.primary} />
        <View style={styles.memberText}>
          <AppText>Socio {member.memberNumber}</AppText>
          <AppText variant="caption">Membresía: {STATUS_LABELS[member.status]}</AppText>
        </View>
        <Icon name="chevron-right" color={colors.textMuted} />
      </Pressable>
    </Card>
  );
}

export function HomeScreen() {
  const memberApi = useMemberApi();
  const loadMember = useCallback(() => memberApi.getMyMembership(), [memberApi]);
  const member = useRemote(loadMember);
  const account = useAccount();
  const [month] = useState(() => presetPeriods()[0]);
  const statement = useStatement(account.data?.accountId, month);
  const dues = useMyDues();
  const lastReceipt = useLastReceipt();

  const refresh = () => {
    member.reload();
    account.reload();
    statement.reload();
    dues.reload();
    lastReceipt.reload();
  };

  return (
    <View style={styles.screen}>
      <ScreenHeader>
        <BrandLogo />
      </ScreenHeader>
      <ScrollView
        testID="home-scroll"
        contentContainerStyle={styles.content}
        refreshControl={
          <RefreshControl
            refreshing={account.loading && account.data !== undefined}
            onRefresh={refresh}
            colors={[colors.primary]}
          />
        }
      >
        <RestrictionNotice member={member.data} />
        {account.error !== undefined && (
          <SavingsFailure error={account.error} onRetry={account.reload} />
        )}
        {account.data ? (
          <>
            <BalanceCard account={account.data} />
            <WithdrawButton />
            <DuesSummaryCard dues={dues} />
            <LastReceipt last={lastReceipt} />
            <RecentMovements
              account={account.data}
              statement={statement}
              accountFailed={account.error !== undefined}
            />
          </>
        ) : (
          account.error === undefined && <Skeleton label="Consultando tu cuenta…" />
        )}
        {member.error !== undefined && (
          <View style={styles.section}>
            <Notice tone="error">{memberErrorMessage(member.error)}</Notice>
            <Button
              label="Reintentar membresía"
              variant="secondary"
              icon="refresh"
              onPress={member.reload}
            />
          </View>
        )}
        {member.data && <MembershipRow member={member.data} />}
        <NotInsured />
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { ...column, padding: space.md, gap: space.lg },
  section: { gap: space.sm },
  list: {
    backgroundColor: colors.surface,
    borderColor: colors.borderSubtle,
    borderWidth: 1,
    borderRadius: radii.card,
    overflow: "hidden",
  },
  empty: { padding: space.md },
  member: {
    minHeight: TOUCH_TARGET,
    flexDirection: "row",
    alignItems: "center",
    gap: space.sm,
  },
  memberText: { flex: 1 },
});
