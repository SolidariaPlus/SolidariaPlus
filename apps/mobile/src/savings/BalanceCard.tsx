import { ACCOUNT_STATUS_LABELS, type SavingsAccount } from "@solidariaplus/savings-api";
import { Pressable, StyleSheet, View } from "react-native";
import { AppText } from "../ui/AppText";
import { Icon } from "../ui/Icon";
import { colors, fonts, radii, space, TOUCH_TARGET } from "../ui/theme";
import { useBalanceVisibility, type Amount } from "./BalanceVisibility";

function Figure({ label, value }: { readonly label: string; readonly value: Amount }) {
  return (
    <View accessible accessibilityLabel={`${label}: ${value.spoken}`} style={styles.figure}>
      <AppText variant="label" style={styles.muted}>
        {label}
      </AppText>
      <AppText style={styles.figureValue}>{value.text}</AppText>
    </View>
  );
}

/** What can be withdrawn comes first; the total and the held amount explain it. */
export function BalanceCard({
  account,
  detailed = false,
}: {
  readonly account: SavingsAccount;
  readonly detailed?: boolean;
}) {
  const { hidden, toggle, amount } = useBalanceVisibility();
  const money = (cents: number) => amount(cents, account.currencyCode);
  const available = money(account.availableBalance);
  const held = account.heldBalance > 0;

  return (
    <View style={styles.card}>
      <View style={styles.heading}>
        <AppText variant="label" style={styles.muted}>
          Saldo disponible
        </AppText>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={hidden ? "Mostrar saldo" : "Ocultar saldo"}
          onPress={toggle}
          android_ripple={{ color: colors.navyAccent, borderless: true }}
          style={styles.eye}
        >
          <Icon name={hidden ? "eye-off-outline" : "eye-outline"} color={colors.onNavy} />
        </Pressable>
      </View>
      <AppText
        accessibilityLabel={`Saldo disponible: ${available.spoken}`}
        adjustsFontSizeToFit
        numberOfLines={1}
        style={styles.balance}
      >
        {available.text}
      </AppText>
      {(detailed || held) && (
        <View style={styles.figures}>
          <Figure label="Saldo en la cuenta" value={money(account.balance)} />
          <Figure label="Retenido" value={money(account.heldBalance)} />
        </View>
      )}
      {held && (
        <AppText variant="caption" style={styles.muted}>
          El monto retenido sigue en la cuenta, pero no se puede retirar.
        </AppText>
      )}
      <AppText variant="caption" style={styles.muted}>
        Cuenta de ahorros terminada en {account.accountId.slice(-6).toUpperCase()} ·{" "}
        {ACCOUNT_STATUS_LABELS[account.status]}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: colors.navy,
    borderRadius: radii.card,
    padding: space.md,
    paddingTop: space.xs,
    gap: space.sm,
  },
  heading: { flexDirection: "row", alignItems: "center", justifyContent: "space-between" },
  eye: {
    width: TOUCH_TARGET,
    height: TOUCH_TARGET,
    marginRight: -space.sm,
    alignItems: "center",
    justifyContent: "center",
  },
  muted: { color: colors.onNavyMuted },
  balance: {
    fontFamily: fonts.headingBold,
    fontSize: 36,
    lineHeight: 46,
    color: colors.onNavy,
    fontVariant: ["tabular-nums"],
    marginTop: -space.sm,
  },
  figures: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: space.lg,
    paddingTop: space.sm,
    borderTopWidth: 1,
    borderTopColor: colors.navyRaised,
  },
  figure: { gap: 2 },
  figureValue: {
    fontFamily: fonts.heading,
    fontSize: 18,
    color: colors.onNavy,
    fontVariant: ["tabular-nums"],
  },
});
