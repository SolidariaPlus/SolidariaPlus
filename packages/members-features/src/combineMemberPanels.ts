import { createElement, Fragment, type ComponentType } from "react";
import type { MemberPanelProps } from "./MemberDetailPage";

/** One panel out of what several domains add to the register page of a member. */
export function combineMemberPanels(
  ...panels: ComponentType<MemberPanelProps>[]
): ComponentType<MemberPanelProps> {
  return function MemberPanels(props) {
    return createElement(Fragment, null, ...panels.map((panel) => createElement(panel, props)));
  };
}
