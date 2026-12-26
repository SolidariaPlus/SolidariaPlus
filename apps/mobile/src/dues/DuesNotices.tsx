import {
  arrearsSummary,
  ContributionsApiError,
  contributionsErrorMessage,
  type ArrearsStatus,
} from "@solidariaplus/contributions-api";
import { StyleSheet, View } from "react-native";
import { useBalanceVisibility } from "../savings/BalanceVisibility";
import { AppText } from "../ui/AppText";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Notice } from "../ui/Notice";
import { space } from "../ui/theme";

export function ArrearsNotice({ arrears }: { readonly arrears: ArrearsStatus }) {
  const { amount } = useBalanceVisibility();
  if (!arrears.inArrears) return null;
  return (
    <Notice tone="warning">{`En mora: ${arrearsSummary(arrears, (cents) => amount(cents).text)}`}</Notice>
  );
}

export function DuesFailure({
  error,
  onRetry,
}: {
  readonly error: unknown;
  readonly onRetry: () => void;
}) {
  // MS-04 learns about a member from an event, shortly after the admission.
  if (error instanceof ContributionsApiError && error.code === "MEMBER_NOT_FOUND") {
    return (
      <Card>
        <AppText variant="title">Todavía no tenemos tus cuotas</AppText>
        <AppText variant="label">
          Aparecen cuando la Junta admite al socio. Si la admisión es reciente, espera unos
          segundos.
        </AppText>
        <Button label="Volver a consultar" variant="secondary" icon="refresh" onPress={onRetry} />
      </Card>
    );
  }
  return (
    <View style={styles.failure}>
      <Notice tone="error">{contributionsErrorMessage(error)}</Notice>
      <Button label="Reintentar cuotas" variant="secondary" icon="refresh" onPress={onRetry} />
    </View>
  );
}

const styles = StyleSheet.create({ failure: { gap: space.sm } });
