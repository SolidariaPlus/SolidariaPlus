import { readFileSync, writeFileSync } from "node:fs";

export interface Bounds {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
}

export interface WindowState {
  readonly bounds: Bounds;
  readonly maximized: boolean;
}

export function readWindowState(file: string): WindowState | undefined {
  try {
    const state = JSON.parse(readFileSync(file, "utf8")) as Partial<WindowState>;
    const { x, y, width, height } = state.bounds ?? ({} as Partial<Bounds>);
    if (![x, y, width, height].every(Number.isInteger)) return undefined;
    return { bounds: state.bounds as Bounds, maximized: state.maximized === true };
  } catch {
    return undefined;
  }
}

export function writeWindowState(file: string, state: WindowState): void {
  try {
    writeFileSync(file, JSON.stringify(state));
  } catch {
    // The next start uses the default size.
  }
}

/** A saved position is useless when its monitor is gone. */
export function isVisibleOn(bounds: Bounds, areas: readonly Bounds[]): boolean {
  const MARGIN = 100;
  return areas.some(
    (area) =>
      bounds.x + bounds.width > area.x + MARGIN &&
      bounds.x < area.x + area.width - MARGIN &&
      bounds.y >= area.y - 10 &&
      bounds.y < area.y + area.height - MARGIN,
  );
}
