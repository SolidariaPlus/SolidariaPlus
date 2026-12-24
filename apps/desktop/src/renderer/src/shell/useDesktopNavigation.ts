import type { ShellChromeProps } from "@solidariaplus/app-features";
import { useCallback, useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router";

export const MAX_SHORTCUTS = 9;
const MOUSE_BACK_BUTTON = 3;

/** Position of the current screen in the history that react-router keeps. */
const historyIndex = () => (window.history.state as { idx?: number } | null)?.idx ?? 0;
const dialogIsOpen = () => document.querySelector('[role="dialog"]') !== null;

export function useBackNavigation() {
  const navigate = useNavigate();
  useLocation(); // Renders again on every screen change.
  // Nothing behind the first screen of the session: it leads to the sign-in pages.
  const [first] = useState(historyIndex);
  const canGoBack = historyIndex() > first;

  const goBack = useCallback(() => {
    if (historyIndex() > first && !dialogIsOpen()) void navigate(-1);
  }, [first, navigate]);

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (!event.altKey || event.key !== "ArrowLeft") return;
      event.preventDefault();
      goBack();
    };
    const onMouse = (event: MouseEvent) => {
      if (event.button === MOUSE_BACK_BUTTON) goBack();
    };
    window.addEventListener("keydown", onKey);
    window.addEventListener("mouseup", onMouse);
    return () => {
      window.removeEventListener("keydown", onKey);
      window.removeEventListener("mouseup", onMouse);
    };
  }, [goBack]);

  return { canGoBack, goBack };
}

/** Ctrl+1 to Ctrl+9 open the sections of the side menu. */
export function useSectionShortcuts(items: ShellChromeProps["items"]) {
  const navigate = useNavigate();
  const { pathname } = useLocation();

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      // AltGr reports Ctrl and Alt together and types characters.
      if (!event.ctrlKey || event.altKey || !/^[1-9]$/.test(event.key)) return;
      const item = items[Number(event.key) - 1];
      if (!item || dialogIsOpen()) return;
      event.preventDefault();
      if (item.to !== pathname) void navigate(item.to);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [items, navigate, pathname]);
}
