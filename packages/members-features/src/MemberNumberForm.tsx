import { Box, Button, Stack } from "@mui/material";
import { memberErrorMessage, type MemberManagementApi } from "@solidariaplus/member-api";
import { FormField, NoticeBanner } from "@solidariaplus/ui";
import { useState, type FormEvent } from "react";
import { useNavigate } from "react-router";

export interface MemberNumberFormProps {
  readonly memberApi: MemberManagementApi;
  readonly submitLabel: string;
  /** Screen of the member found. */
  readonly destination: (memberId: string) => string;
}

/** Finds a member from the number that they give at the window. */
export function MemberNumberForm({ memberApi, submitLabel, destination }: MemberNumberFormProps) {
  const navigate = useNavigate();
  const [number, setNumber] = useState("");
  const [problem, setProblem] = useState<string>();
  const [failure, setFailure] = useState<string>();
  const [pending, setPending] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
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
      const [found] = members;
      if (found) navigate(destination(found.memberId));
      else setProblem("No hay un socio con ese número.");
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
      onSubmit={(event: FormEvent<HTMLFormElement>) => void submit(event)}
    >
      {failure && <NoticeBanner tone="error">{failure}</NoticeBanner>}
      <Box sx={{ display: "flex", gap: 1, alignItems: "flex-start" }}>
        <FormField
          label="Número de socio"
          value={number}
          autoComplete="off"
          errorText={problem}
          onChange={(event) => setNumber(event.target.value.replace(/\D/g, "").slice(0, 10))}
          inputProps={{ inputMode: "numeric" }}
        />
        <Button type="submit" variant="contained" loading={pending} sx={{ mt: 3.5, flexShrink: 0 }}>
          {submitLabel}
        </Button>
      </Box>
    </Stack>
  );
}
