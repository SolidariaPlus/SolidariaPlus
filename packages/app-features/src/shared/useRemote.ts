import { createContext, useCallback, useContext, useEffect, useState } from "react";

/** Last answers of this session, so a screen that was already seen paints at once when reopened. */
export const RemoteCacheContext = createContext<Map<string, unknown> | undefined>(undefined);

interface Result<T> {
  readonly load: () => Promise<T>;
  readonly version: number;
  readonly data?: T;
  readonly error?: unknown;
}

export interface Remote<T> {
  readonly data: T | undefined;
  readonly error: unknown;
  readonly loading: boolean;
  readonly reload: () => void;
}

/**
 * Runs {@code load} again whenever its identity changes or {@code reload} is called. With a
 * {@code cacheKey}, the previous answer is shown while the new one is on its way.
 */
export function useRemote<T>(load: () => Promise<T>, cacheKey?: string): Remote<T> {
  const cache = useContext(RemoteCacheContext);
  const [version, setVersion] = useState(0);
  const [result, setResult] = useState<Result<T>>();

  useEffect(() => {
    let active = true;
    load().then(
      (data) => {
        if (!active) return;
        if (cacheKey) cache?.set(cacheKey, data);
        setResult({ load, version, data });
      },
      (error: unknown) => {
        if (!active) return;
        if (cacheKey) cache?.delete(cacheKey);
        setResult({ load, version, error });
      },
    );
    return () => {
      active = false;
    };
  }, [load, version, cache, cacheKey]);

  const reload = useCallback(() => setVersion((value) => value + 1), []);
  const sameRequest = result?.load === load ? result : undefined;
  const loading = sameRequest?.version !== version;
  const cached = cacheKey ? (cache?.get(cacheKey) as T | undefined) : undefined;
  return {
    data: sameRequest?.data ?? cached,
    error: loading ? undefined : sameRequest?.error,
    loading,
    reload,
  };
}
