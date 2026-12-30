import type { Due } from "@solidariaplus/contributions-api";
import { useState } from "react";
import { FlatList, Pressable, RefreshControl, StyleSheet, View } from "react-native";
import { DueRow } from "../dues/DueRow";
import { DueSheet } from "../dues/DueSheet";
import { ArrearsNotice, DuesFailure } from "../dues/DuesNotices";
import { useMyDues } from "../dues/useMyDues";
import { useBalanceVisibility } from "../savings/BalanceVisibility";
import { AppText } from "../ui/AppText";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { ScreenHeader } from "../ui/ScreenHeader";
import { Skeleton } from "../ui/Skeleton";
import { column, colors, fonts, space, TOUCH_TARGET } from "../ui/theme";

function Total({ cents }: { readonly cents: number }) {
  const { hidden, toggle, amount } = useBalanceVisibility();
  const total = amount(cents);
  return (
    <Card>
      <View style={styles.total}>
        <View
          accessible
          accessibilityLabel={`Total pendiente: ${total.spoken}`}
          style={styles.grow}
        >
          <AppText variant="label">Total pendiente</AppText>
          <AppText adjustsFontSizeToFit numberOfLines={1} style={styles.figure}>
            {total.text}
          </AppText>
        </View>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={hidden ? "Mostrar montos" : "Ocultar montos"}
          onPress={toggle}
          android_ripple={{ color: colors.infoBorder, borderless: true }}
          style={styles.eye}
        >
          <Icon name={hidden ? "eye-off-outline" : "eye-outline"} color={colors.primary} />
        </Pressable>
      </View>
      <AppText variant="caption">Las cuotas se pagan en la ventanilla de tu caja.</AppText>
    </Card>
  );
}

/** RF-04-11 and 12: the unpaid dues of the member, oldest first, as payments settle them. */
export function DuesScreen() {
  const { data, error, loading, reload } = useMyDues();
  const [selected, setSelected] = useState<Due>();

  return (
    <View style={styles.screen}>
      <ScreenHeader title="Cuotas" />
      <FlatList
        testID="dues-list"
        contentContainerStyle={column}
        data={data?.dues ?? []}
        keyExtractor={(due) => due.dueId}
        refreshControl={
          <RefreshControl
            refreshing={loading && data !== undefined}
            onRefresh={reload}
            colors={[colors.primary]}
          />
        }
        renderItem={({ item }) => <DueRow due={item} onPress={() => setSelected(item)} />}
        ListHeaderComponent={
          <View style={styles.block}>
            {error !== undefined && <DuesFailure error={error} onRetry={reload} />}
            {!data && error === undefined && <Skeleton label="Consultando tus cuotas…" />}
            {data && (
              <>
                <ArrearsNotice arrears={data.arrears} />
                <Total cents={data.totalOutstanding} />
                {data.dues.length === 0 ? (
                  <View style={styles.empty}>
                    <Icon name="check-circle-outline" color={colors.success} size={40} />
                    <AppText variant="title">Sin cuotas pendientes</AppText>
                    <AppText variant="label">Todo lo emitido hasta hoy está pagado.</AppText>
                  </View>
                ) : (
                  <AppText variant="title">Por pagar</AppText>
                )}
              </>
            )}
          </View>
        }
      />
      <DueSheet due={selected} onClose={() => setSelected(undefined)} />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  block: { padding: space.md, gap: space.md },
  total: { flexDirection: "row", alignItems: "center", gap: space.sm },
  grow: { flex: 1 },
  figure: {
    fontFamily: fonts.headingBold,
    fontSize: 32,
    lineHeight: 42,
    fontVariant: ["tabular-nums"],
  },
  eye: {
    width: TOUCH_TARGET,
    height: TOUCH_TARGET,
    alignItems: "center",
    justifyContent: "center",
  },
  empty: { alignItems: "center", gap: space.sm, paddingVertical: space.xl },
});
