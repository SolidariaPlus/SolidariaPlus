import { tellerErrorMessage, type Receipt } from "@solidariaplus/teller-api";
import { useState } from "react";
import { FlatList, RefreshControl, StyleSheet, View } from "react-native";
import { ReceiptRow } from "../teller/ReceiptRow";
import { ReceiptSheet } from "../teller/ReceiptSheet";
import { useMyReceipts } from "../teller/useMyReceipts";
import { AppText } from "../ui/AppText";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { Notice } from "../ui/Notice";
import { ScreenHeader } from "../ui/ScreenHeader";
import { Skeleton } from "../ui/Skeleton";
import { colors, column, space } from "../ui/theme";

/** RF-08: what the member has deposited, paid and withdrawn at the window. */
export function ReceiptsScreen() {
  const { receipts, error, loading, reload, hasMore, loadMore, loadingMore, moreError } =
    useMyReceipts();
  const [selected, setSelected] = useState<Receipt>();

  return (
    <View style={styles.screen}>
      <ScreenHeader title="Comprobantes" />
      <FlatList
        testID="receipts-list"
        data={receipts ?? []}
        keyExtractor={(receipt) => receipt.transactionId}
        contentContainerStyle={column}
        refreshControl={
          <RefreshControl
            refreshing={loading && receipts !== undefined}
            onRefresh={reload}
            colors={[colors.primary]}
          />
        }
        renderItem={({ item }) => <ReceiptRow receipt={item} onPress={() => setSelected(item)} />}
        ListHeaderComponent={
          <View style={styles.block}>
            {error !== undefined && (
              <>
                <Notice tone="error">{tellerErrorMessage(error)}</Notice>
                <Button
                  label="Reintentar comprobantes"
                  variant="secondary"
                  icon="refresh"
                  onPress={reload}
                />
              </>
            )}
            {!receipts && error === undefined && <Skeleton label="Cargando tus comprobantes…" />}
            {receipts?.length === 0 && (
              <View style={styles.empty}>
                <Icon name="receipt-text-outline" color={colors.textMuted} size={40} />
                <AppText variant="title">Aún no tienes comprobantes</AppText>
                <AppText variant="label">Aparecen al operar en la ventanilla de tu caja.</AppText>
              </View>
            )}
          </View>
        }
        ListFooterComponent={
          <View style={styles.block}>
            {moreError !== undefined && (
              <Notice tone="error">{tellerErrorMessage(moreError)}</Notice>
            )}
            {hasMore && (
              <Button
                label="Ver más"
                variant="secondary"
                loading={loadingMore}
                onPress={loadMore}
              />
            )}
          </View>
        }
      />
      {selected && <ReceiptSheet receipt={selected} onClose={() => setSelected(undefined)} />}
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  block: { padding: space.md, gap: space.md },
  empty: { alignItems: "center", gap: space.sm, paddingVertical: space.xl },
});
