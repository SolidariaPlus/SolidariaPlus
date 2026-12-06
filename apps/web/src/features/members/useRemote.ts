import { useCallback, useEffect, useState } from "react";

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

/** Runs {@code load} again whenever its identity changes or {@code reload} is called. */
export function useRemote<T>(load: () => Promise<T>): Remote<T> {
  const [version, setVersion] = useState(0);
  const [result, setResult] = useState<Result<T>>();

  useEffect(() => {
    let active = true;
    load().then(
      (data) => active && setResult({ load, version, data }),
      (error: unknown) => active && setResult({ load, version, error }),
    );
    return () => {
      active = false;
    };
  }, [load, version]);

  const reload = useCallback(() => setVersion((value) => value + 1), []);
  const sameRequest = result?.load === load ? result : undefined;
  const loading = sameRequest?.version !== version;
  return {
    data: sameRequest?.data,
    error: loading ? undefined : sameRequest?.error,
    loading,
    reload,
  };
}
