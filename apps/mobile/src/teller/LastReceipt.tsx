import type { Receipt } from "@solidariaplus/teller-api";
import { useCallback, useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRemote, type Remote } from "../shared/useRemote";
import { AppText } from "../ui/AppText";
import { colors, radii, space } from "../ui/theme";
import { ReceiptRow } from "./ReceiptRow";
import { ReceiptSheet } from "./ReceiptSheet";
import { useTellerApi } from "./TellerApiContext";

export function useLastReceipt() {
  const api = useTellerApi();
  const load = useCallback(async () => (await api.listMyReceipts()).nodes[0], [api]);
  return useRemote(load);
}

/** A courtesy on the home tab: without it the receipts tab still has everything. */
export function LastReceipt({ last }: { readonly last: Remote<Receipt | undefined> }) {
  const [open, setOpen] = useState(false);
  const receipt = last.data;
  if (!receipt) return null;
  return (
    <View style={styles.section}>
      <AppText variant="title">Último comprobante</AppText>
      <View style={styles.list}>
        <ReceiptRow receipt={receipt} onPress={() => setOpen(true)} />
      </View>
      {open && <ReceiptSheet receipt={receipt} onClose={() => setOpen(false)} />}
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: space.sm },
  list: {
    borderColor: colors.borderSubtle,
    borderWidth: 1,
    borderRadius: radii.card,
    overflow: "hidden",
  },
});
