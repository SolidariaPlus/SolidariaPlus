import { useNavigation } from "@react-navigation/native";
import { Pressable, StyleSheet, View } from "react-native";
import { useBalanceVisibility } from "../savings/BalanceVisibility";
import type { TabNavigation } from "../screens/tabs";
import { AppText } from "../ui/AppText";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { Skeleton } from "../ui/Skeleton";
import { colors, fonts, space, TOUCH_TARGET } from "../ui/theme";
import { ArrearsNotice, DuesFailure } from "./DuesNotices";
import type { useMyDues } from "./useMyDues";

/** What the member owes, on the home tab. */
export function DuesSummaryCard({ dues }: { readonly dues: ReturnType<typeof useMyDues> }) {
  const navigation = useNavigation<TabNavigation>();
  const { amount } = useBalanceVisibility();
  const { data, error, reload } = dues;

  if (error !== undefined) return <DuesFailure error={error} onRetry={reload} />;
  if (!data) return <Skeleton label="Consultando tus cuotas…" lines={2} />;
  const total = amount(data.totalOutstanding);

  return (
    <View style={styles.section}>
      <ArrearsNotice arrears={data.arrears} />
      <Card>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Cuotas por pagar: ${total.spoken}`}
          accessibilityHint="Ver mis cuotas"
          onPress={() => navigation.navigate("Cuotas")}
          android_ripple={{ color: colors.infoBorder }}
          style={styles.row}
        >
          <Icon name="receipt-text-outline" color={colors.primary} />
          <View style={styles.text}>
            <AppText variant="label">Cuotas por pagar</AppText>
            <AppText style={styles.total}>{total.text}</AppText>
          </View>
          <Icon name="chevron-right" color={colors.textMuted} />
        </Pressable>
      </Card>
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: space.sm },
  row: { minHeight: TOUCH_TARGET, flexDirection: "row", alignItems: "center", gap: space.sm },
  text: { flex: 1 },
  total: { fontFamily: fonts.heading, fontSize: 20, fontVariant: ["tabular-nums"] },
});
