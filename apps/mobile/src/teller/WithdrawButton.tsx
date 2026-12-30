import { useState } from "react";
import { Button } from "../ui/Button";
import { WithdrawSheet } from "./WithdrawSheet";

export function WithdrawButton() {
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button label="Retirar en ventanilla" icon="cash-fast" onPress={() => setOpen(true)} />
      {open && <WithdrawSheet onClose={() => setOpen(false)} />}
    </>
  );
}
