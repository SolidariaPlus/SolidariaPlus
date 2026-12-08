import { useCallback, useEffect, useState } from "react";

interface Result<T> {
  readonly version: number;
  readonly data: T | undefined;
  readonly error: unknown;
}

export interface Remote<T> {
  /** Last successful answer; a failed refresh keeps it. */
  readonly data: T | undefined;
  readonly error: unknown;
  readonly loading: boolean;
  readonly reload: () => void;
}

export function useRemote<T>(load: () => Promise<T>): Remote<T> {
  const [version, setVersion] = useState(0);
  const [result, setResult] = useState<Result<T>>();

  useEffect(() => {
    let active = true;
    load().then(
      (data) => active && setResult({ version, data, error: undefined }),
      (error: unknown) =>
        active && setResult((previous) => ({ version, data: previous?.data, error })),
    );
    return () => {
      active = false;
    };
  }, [load, version]);

  const reload = useCallback(() => setVersion((value) => value + 1), []);
  const loading = result?.version !== version;
  return {
    data: result?.data,
    error: loading ? undefined : result?.error,
    loading,
    reload,
  };
}
