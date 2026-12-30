import { operationLabel, PURPOSE_LABELS, type Receipt } from "@solidariaplus/teller-api";
import { useCallback } from "react";
import { StyleSheet, View } from "react-native";
import { formatDateTime } from "../member/format";
import { useRemote } from "../shared/useRemote";
import { AppText } from "../ui/AppText";
import { BottomSheet } from "../ui/BottomSheet";
import { Button } from "../ui/Button";
import { Notice } from "../ui/Notice";
import { colors, fonts, space } from "../ui/theme";
import { useBalanceVisibility, type Amount } from "../savings/BalanceVisibility";
import { useReceiptAmount } from "./receiptAmount";
import { useTellerApi } from "./TellerApiContext";

function Line({ label, value }: { readonly label: string; readonly value: string | Amount }) {
  const { text, spoken } = typeof value === "string" ? { text: value, spoken: value } : value;
  return (
    <View accessible accessibilityLabel={`${label}: ${spoken}`} style={styles.line}>
      <AppText variant="label">{label}</AppText>
      <AppText selectable style={styles.value}>
        {text}
      </AppText>
    </View>
  );
}

/** A receipt, checked against the records of the association. */
export function ReceiptSheet({
  receipt,
  onClose,
}: {
  readonly receipt: Receipt;
  readonly onClose: () => void;
}) {
  const api = useTellerApi();
  const { folio, total, verificationCode } = receipt;
  const verify = useCallback(
    async () =>
      folio && verificationCode ? api.verifyReceipt(folio, total, verificationCode) : undefined,
    [api, folio, total, verificationCode],
  );
  const { data: genuine } = useRemote(verify);
  const value = useReceiptAmount()(receipt);
  const { amount } = useBalanceVisibility();
  return (
    <BottomSheet visible onClose={onClose}>
      <AppText variant="title">{operationLabel(receipt)}</AppText>
      <AppText variant="label">{formatDateTime(receipt.recordedAt)}</AppText>
      {folio && <Line label="Folio" value={folio} />}
      {receipt.items.map((item, index) => (
        <Line
          key={`${item.purpose}-${index}`}
          label={PURPOSE_LABELS[item.purpose]}
          value={amount(item.amount)}
        />
      ))}
      <Line label="Total" value={value} />
      {verificationCode && <Line label="Código de verificación" value={verificationCode} />}
      {genuine === true && <Notice tone="success">Verificado con la asociación</Notice>}
      {genuine === false && (
        <Notice tone="error">
          Este comprobante no coincide con los registros de la asociación.
        </Notice>
      )}
      <Button label="Entendido" variant="secondary" onPress={onClose} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  line: {
    flexDirection: "row",
    flexWrap: "wrap",
    justifyContent: "space-between",
    gap: space.sm,
    paddingBottom: space.sm,
    borderBottomWidth: 1,
    borderBottomColor: colors.borderSubtle,
  },
  value: { fontFamily: fonts.bodySemiBold, fontVariant: ["tabular-nums"] },
});
