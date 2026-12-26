import { MemberNumberForm } from "@solidariaplus/members-features";
import { useSavingsApis } from "./SavingsContext";

/** Opens the account of a member from their number. */
export function LookupForm() {
  const { memberApi } = useSavingsApis();
  return (
    <MemberNumberForm
      memberApi={memberApi}
      submitLabel="Ver cuenta"
      destination={(memberId) => `/members/${memberId}/savings`}
    />
  );
}
