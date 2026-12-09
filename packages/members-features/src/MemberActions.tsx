import { Button, Stack, Typography } from "@mui/material";
import { MemberApiError, memberErrorMessage, type Member } from "@solidariaplus/member-api";
import { ConfirmDialog, FormField, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState, type FormEvent } from "react";
import { todayInGuayaquil } from "./labels";
import { useMemberApi } from "./MemberApiContext";

interface ActionProps {
  readonly member: Member;
  readonly onDone: (message: string) => void;
}

/** Runs one change at a time and keeps its error next to the form that asked for it. */
function useChange(onDone: (message: string) => void) {
  const [error, setError] = useState<unknown>();
  const [pending, setPending] = useState(false);
  const run = (change: () => Promise<void>, message: string) => {
    setError(undefined);
    setPending(true);
    return change()
      .then(() => onDone(message))
      .catch(setError)
      .finally(() => setPending(false));
  };
  const invalid = (field: string) =>
    error instanceof MemberApiError && error.invalidFields.includes(field);
  return { run, pending, invalid, error };
}

function ChangeError({ error }: { readonly error: unknown }) {
  return error ? <NoticeBanner tone="error">{memberErrorMessage(error)}</NoticeBanner> : null;
}

/** The decisions of the Board that the current status of the member allows. */
export function BoardActions({ member, onDone }: ActionProps) {
  if (member.status === "PENDING") {
    return (
      <>
        <AdmitForm member={member} onDone={onDone} />
        <RejectForm member={member} onDone={onDone} />
      </>
    );
  }
  if (member.status !== "ACTIVE" && member.status !== "SUSPENDED") return null;
  return (
    <>
      <StatusChange member={member} onDone={onDone} />
      <ExcludeForm member={member} onDone={onDone} />
    </>
  );
}

function AdmitForm({ member, onDone }: ActionProps) {
  const api = useMemberApi();
  const { run, pending, invalid, error } = useChange(onDone);
  const [certificate, setCertificate] = useState("");
  const [admissionDate, setAdmissionDate] = useState(todayInGuayaquil);
  const [missing, setMissing] = useState(false);

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const certificateNumber = Number(certificate);
    setMissing(certificateNumber < 1);
    if (certificateNumber < 1 || !admissionDate) return;
    void run(
      () => api.admitMember({ memberId: member.memberId, certificateNumber, admissionDate }),
      "Candidato admitido. Su cuenta se crea en unos segundos; luego ventanilla puede emitir el código de activación.",
    );
  };

  return (
    <SurfaceCard>
      <Stack component="form" spacing={2} noValidate onSubmit={submit}>
        <Typography variant="h3" component="h2">
          Admitir candidato
        </Typography>
        <ChangeError error={error} />
        <FormField
          label="Número de certificado de aportación"
          value={certificate}
          autoComplete="off"
          errorText={
            missing || invalid("certificateNumber")
              ? "Escribe un número positivo que no esté usado."
              : undefined
          }
          onChange={(event) => setCertificate(event.target.value.replace(/\D/g, "").slice(0, 9))}
          inputProps={{ inputMode: "numeric" }}
        />
        <FormField
          label="Fecha de admisión"
          type="date"
          value={admissionDate}
          errorText={invalid("admissionDate") ? "No puede ser una fecha futura." : undefined}
          onChange={(event) => setAdmissionDate(event.target.value)}
          inputProps={{ max: todayInGuayaquil() }}
        />
        <Button
          type="submit"
          variant="contained"
          loading={pending}
          sx={{ alignSelf: "flex-start" }}
        >
          Admitir
        </Button>
      </Stack>
    </SurfaceCard>
  );
}

function RejectForm({ member, onDone }: ActionProps) {
  const api = useMemberApi();
  const { run, pending, error } = useChange(onDone);
  const [reason, setReason] = useState("");

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void run(() => api.rejectCandidate(member.memberId, reason.trim()), "Candidatura rechazada.");
  };

  return (
    <SurfaceCard>
      <Stack component="form" spacing={2} noValidate onSubmit={submit}>
        <Typography variant="h3" component="h2">
          Rechazar candidato
        </Typography>
        <ChangeError error={error} />
        <FormField
          label="Motivo del rechazo"
          value={reason}
          autoComplete="off"
          onChange={(event) => setReason(event.target.value)}
          inputProps={{ maxLength: 500 }}
        />
        <Button
          type="submit"
          variant="outlined"
          loading={pending}
          disabled={!reason.trim()}
          sx={{ alignSelf: "flex-start" }}
        >
          Rechazar
        </Button>
      </Stack>
    </SurfaceCard>
  );
}

function StatusChange({ member, onDone }: ActionProps) {
  const api = useMemberApi();
  const { run, pending, error } = useChange(onDone);
  const suspended = member.status === "SUSPENDED";

  return (
    <SurfaceCard>
      <Stack spacing={2} sx={{ alignItems: "flex-start" }}>
        <Typography variant="h3" component="h2">
          {suspended ? "Reincorporar socio" : "Suspender socio"}
        </Typography>
        <ChangeError error={error} />
        <Button
          variant="outlined"
          loading={pending}
          onClick={() =>
            void (suspended
              ? run(() => api.reinstateMember(member.memberId), "Socio reincorporado.")
              : run(() => api.suspendMember(member.memberId), "Socio suspendido."))
          }
        >
          {suspended ? "Reincorporar" : "Suspender"}
        </Button>
      </Stack>
    </SurfaceCard>
  );
}

function ExcludeForm({ member, onDone }: ActionProps) {
  const api = useMemberApi();
  const { run, pending, error } = useChange(onDone);
  const [minutesNumber, setMinutesNumber] = useState("");
  const [minutesDate, setMinutesDate] = useState("");
  const [confirming, setConfirming] = useState(false);

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setConfirming(true);
  };

  return (
    <SurfaceCard>
      <Stack component="form" spacing={2} noValidate onSubmit={submit}>
        <Typography variant="h3" component="h2">
          Excluir socio
        </Typography>
        <ChangeError error={error} />
        <FormField
          label="Número de acta de la Asamblea"
          value={minutesNumber}
          autoComplete="off"
          onChange={(event) => setMinutesNumber(event.target.value)}
          inputProps={{ maxLength: 50 }}
        />
        <FormField
          label="Fecha del acta"
          type="date"
          value={minutesDate}
          onChange={(event) => setMinutesDate(event.target.value)}
          inputProps={{ max: todayInGuayaquil() }}
        />
        <Button
          type="submit"
          variant="outlined"
          color="error"
          disabled={!minutesNumber.trim() || !minutesDate}
          sx={{ alignSelf: "flex-start" }}
        >
          Excluir
        </Button>
      </Stack>
      <ConfirmDialog
        open={confirming}
        title={`¿Excluir al socio ${member.memberNumber}?`}
        confirmLabel="Sí, excluir"
        pending={pending}
        onCancel={() => setConfirming(false)}
        onConfirm={() =>
          void run(
            () =>
              api.excludeMember({
                memberId: member.memberId,
                minutesNumber: minutesNumber.trim(),
                minutesDate,
              }),
            "Socio excluido. Su acceso queda deshabilitado.",
          ).finally(() => setConfirming(false))
        }
      >
        La exclusión es definitiva y cierra el acceso del socio.
      </ConfirmDialog>
    </SurfaceCard>
  );
}
