import { colors } from "@solidariaplus/ui/tokens";

/** Soft blue wash that marks the row under the pointer. */
export const ROW_HOVER = {
  "&:hover": {
    backgroundImage: `linear-gradient(90deg, ${colors.infoSurface}, ${colors.infoBorder}80)`,
  },
};
