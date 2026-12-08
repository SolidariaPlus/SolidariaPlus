import type { Member, MemberStatus } from "@solidariaplus/member-api";
import { StyleSheet, View } from "react-native";
import { AppText } from "../ui/AppText";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { colors, fonts, radii, space } from "../ui/theme";
import { formatDate, formatDateTime } from "./format";
import { BOND_TYPE_LABELS, formatBusinessDate, RESTRICTION_LABELS, STATUS_LABELS } from "./labels";

const STATUS_TONES: Readonly<Record<MemberStatus, { color: string; surface: string }>> = {
  PENDING: { color: colors.info, surface: colors.infoSurface },
  ACTIVE: { color: colors.success, surface: colors.successSurface },
  SUSPENDED: { color: colors.warning, surface: colors.warningSurface },
  EXCLUDED: { color: colors.textMuted, surface: colors.surfaceMuted },
  WITHDRAWN: { color: colors.textMuted, surface: colors.surfaceMuted },
};

function Field({ label, value }: { readonly label: string; readonly value: string }) {
  return (
    <View accessible style={styles.field}>
      <AppText variant="label">{label}</AppText>
      <AppText>{value}</AppText>
    </View>
  );
}

function Right({ label, granted }: { readonly label: string; readonly granted: boolean }) {
  const color = granted ? colors.success : colors.textMuted;
  return (
    <View accessible style={styles.right}>
      <Icon name={granted ? "check-circle" : "close-circle-outline"} color={color} />
      <AppText style={styles.rightLabel}>{label}</AppText>
      <AppText style={[styles.answer, { color }]}>{granted ? "Sí" : "No"}</AppText>
    </View>
  );
}

/** Register data and eligibility of the member, as MS-01 returns them. */
export function MembershipDetails({ member }: { readonly member: Member }) {
  const { eligibility } = member;
  const tone = STATUS_TONES[member.status];
  return (
    <>
      <Card>
        <View style={styles.heading}>
          <AppText variant="title">Socio {member.memberNumber}</AppText>
          <View style={[styles.chip, { backgroundColor: tone.surface }]}>
            <AppText variant="label" style={{ color: tone.color }}>
              {STATUS_LABELS[member.status]}
            </AppText>
          </View>
        </View>
        <Field label="Vínculo común" value={BOND_TYPE_LABELS[member.bondType]} />
        <Field label="Registrado" value={formatDate(member.registeredAt)} />
        <Field
          label="Admitido"
          value={member.admissionDate ? formatBusinessDate(member.admissionDate) : "Aún no"}
        />
        <Field
          label="Certificado de aportación"
          value={member.certificateNumber?.toString() ?? "Sin certificado"}
        />
      </Card>
      <Card>
        <AppText variant="title">Derechos vigentes</AppText>
        <Right label="Puede realizar transacciones" granted={eligibility.canTransact} />
        <Right label="Puede solicitar crédito" granted={eligibility.canApplyForCredit} />
        <Right label="Puede votar" granted={eligibility.canVote} />
        <Field
          label="Restricciones"
          value={
            eligibility.restrictions.map((code) => RESTRICTION_LABELS[code]).join(", ") || "Ninguna"
          }
        />
        <AppText variant="caption">
          Vigente desde el {formatDateTime(eligibility.effectiveAt)}.
        </AppText>
      </Card>
    </>
  );
}

const styles = StyleSheet.create({
  heading: {
    flexDirection: "row",
    flexWrap: "wrap",
    alignItems: "center",
    justifyContent: "space-between",
    gap: space.sm,
  },
  chip: { paddingHorizontal: space.sm, paddingVertical: space.xs, borderRadius: radii.control },
  field: { gap: 2 },
  right: { flexDirection: "row", alignItems: "center", gap: space.sm },
  rightLabel: { flex: 1 },
  answer: { fontFamily: fonts.bodySemiBold },
});
