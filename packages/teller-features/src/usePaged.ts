import type { Page } from "@solidariaplus/teller-api";
import { useCallback, useEffect, useMemo, useState } from "react";

type Load<T> = (after?: string) => Promise<Page<T>>;

interface State<T> {
  readonly request: { readonly load: Load<T> };
  readonly items?: readonly T[] | undefined;
  readonly cursor?: string | undefined;
  readonly hasMore: boolean;
  readonly loading: boolean;
  readonly error?: unknown;
}

const answered = <T>(request: State<T>["request"], items: readonly T[], page: Page<T>) => ({
  request,
  items,
  cursor: page.endCursor,
  hasMore: page.hasNextPage,
  loading: false,
});

/** A cursor-paged list. {@code load} must be stable; a new one starts the list again. */
export function usePaged<T>(load: Load<T>) {
  const [version, setVersion] = useState(0);
  const request = useMemo(() => ({ load, version }), [load, version]);
  const [state, setState] = useState<State<T>>();

  useEffect(() => {
    let active = true;
    request.load().then(
      (page) => active && setState(answered(request, page.nodes, page)),
      (error: unknown) => active && setState({ request, hasMore: false, loading: false, error }),
    );
    return () => {
      active = false;
    };
  }, [request]);

  const current = state?.request.load === load ? state : undefined;

  const loadMore = () => {
    if (!current?.items || current.loading) return;
    const shown = current.items;
    const later = (next: (previous: State<T>) => State<T>) =>
      setState((previous) => (previous?.request === current.request ? next(previous) : previous));
    setState({ ...current, loading: true, error: undefined });
    load(current.cursor).then(
      (page) => later(() => answered(current.request, [...shown, ...page.nodes], page)),
      (error: unknown) => later((previous) => ({ ...previous, loading: false, error })),
    );
  };

  const reload = useCallback(() => setVersion((value) => value + 1), []);

  return {
    items: current?.items,
    hasMore: current?.hasMore ?? false,
    loading: state?.request !== request || state.loading,
    error: current?.error,
    loadMore,
    reload,
  };
}
