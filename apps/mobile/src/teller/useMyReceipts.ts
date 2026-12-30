import type { Receipt } from "@solidariaplus/teller-api";
import { useCallback, useState } from "react";
import { useRemote } from "../shared/useRemote";
import { useTellerApi } from "./TellerApiContext";

/** Receipts of the signed-in member, newest first: one page, then older ones on demand. */
export function useMyReceipts() {
  const api = useTellerApi();
  const load = useCallback(() => api.listMyReceipts(), [api]);
  const first = useRemote(load);
  const [more, setMore] = useState<{
    readonly of: object;
    readonly items: readonly Receipt[];
    readonly cursor: string | undefined;
  }>();
  const [loadingMore, setLoadingMore] = useState(false);
  const [moreError, setMoreError] = useState<unknown>();

  // Older pages belong to one first page: a newer one starts the list again.
  const older = more && more.of === first.data ? more : undefined;
  const cursor = older ? older.cursor : first.data?.endCursor;
  const hasMore = older ? older.cursor !== undefined : (first.data?.hasNextPage ?? false);

  const loadMore = () => {
    const of = first.data;
    if (!of) return;
    setLoadingMore(true);
    setMoreError(undefined);
    api
      .listMyReceipts(cursor)
      .then(
        (page) =>
          setMore({
            of,
            items: [...(older?.items ?? []), ...page.nodes],
            cursor: page.hasNextPage ? page.endCursor : undefined,
          }),
        setMoreError,
      )
      .finally(() => setLoadingMore(false));
  };

  return {
    receipts: first.data && [...first.data.nodes, ...(older?.items ?? [])],
    error: first.error,
    loading: first.loading,
    reload: first.reload,
    hasMore,
    loadMore,
    loadingMore,
    moreError,
  };
}
