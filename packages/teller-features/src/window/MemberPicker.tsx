import { Box, Button, Chip, Stack, Typography } from "@mui/material";
import {
  memberErrorMessage,
  type Member,
  type MemberManagementApi,
} from "@solidariaplus/member-api";
import { AlertTriangleIcon, CheckIcon, FormField, NoticeBanner } from "@solidariaplus/ui";
import { colors, radii } from "@solidariaplus/ui/tokens";
import { useState, type FormEvent } from "react";

export function MemberPicker({
  memberApi,
  onSelect,
}: {
  readonly memberApi: MemberManagementApi;
  onSelect(member: Member | undefined): void;
}) {
  const [number, setNumber] = useState("");
  const [member, setMember] = useState<Member>();
  const [problem, setProblem] = useState<string>();
  const [failure, setFailure] = useState<string>();
  const [pending, setPending] = useState(false);

  const show = (found: Member | undefined) => {
    setMember(found);
    onSelect(found);
  };

  const search = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setProblem(undefined);
    setFailure(undefined);
    if (!number) {
      setProblem("Escribe el número de socio.");
      return;
    }
    setPending(true);
    try {
      const { members } = await memberApi.listMembers({ memberNumber: number });
      show(members[0]);
      if (!members[0]) setProblem("No hay un socio con ese número.");
    } catch (error) {
      setFailure(memberErrorMessage(error));
    } finally {
      setPending(false);
    }
  };

  return (
    <Stack
      component="form"
      noValidate
      spacing={1.5}
      onSubmit={(event: FormEvent<HTMLFormElement>) => void search(event)}
    >
      {failure && <NoticeBanner tone="error">{failure}</NoticeBanner>}
      <Box sx={{ display: "flex", gap: 1, alignItems: "flex-start" }}>
        <FormField
          label="Número de socio"
          value={number}
          autoFocus
          autoComplete="off"
          errorText={problem}
          onChange={(event) => {
            setNumber(event.target.value.replace(/\D/g, "").slice(0, 10));
            if (member) show(undefined);
          }}
          inputProps={{ inputMode: "numeric" }}
        />
        <Button type="submit" variant="outlined" loading={pending} sx={{ mt: 3.5, flexShrink: 0 }}>
          Buscar
        </Button>
      </Box>
      {member && (
        <Box
          sx={{
            display: "flex",
            flexWrap: "wrap",
            gap: 1,
            alignItems: "center",
            justifyContent: "space-between",
            px: 2,
            py: 1.5,
            borderRadius: `${radii.control}px`,
            bgcolor: colors.surfaceMuted,
          }}
        >
          <Typography sx={{ fontWeight: 600 }}>Socio {member.memberNumber}</Typography>
          {member.eligibility.canTransact ? (
            <Chip
              size="small"
              icon={<CheckIcon size={14} />}
              label="Habilitado"
              sx={{ bgcolor: colors.successSurface, color: colors.success, fontWeight: 600 }}
            />
          ) : (
            <Chip
              size="small"
              icon={<AlertTriangleIcon size={14} />}
              label="No habilitado"
              sx={{ bgcolor: colors.warningSurface, color: colors.warning, fontWeight: 600 }}
            />
          )}
        </Box>
      )}
    </Stack>
  );
}
