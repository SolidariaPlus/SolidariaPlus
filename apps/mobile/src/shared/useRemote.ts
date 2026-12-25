import { useCallback, useEffect, useState } from "react";

interface Result<T> {
  readonly load: () => Promise<T>;
  readonly version: number;
  readonly data: T | undefined;
  readonly error: unknown;
}

export interface Remote<T> {
  /** Last successful answer to this question; a failed refresh keeps it. */
  readonly data: T | undefined;
  readonly error: unknown;
  readonly loading: boolean;
  readonly reload: () => void;
}

/** A new `load` is a new question: the answer to the previous one is never shown for it. */
export function useRemote<T>(load: () => Promise<T>): Remote<T> {
  const [version, setVersion] = useState(0);
  const [result, setResult] = useState<Result<T>>();

  useEffect(() => {
    let active = true;
    load().then(
      (data) => active && setResult({ load, version, data, error: undefined }),
      (error: unknown) =>
        active &&
        setResult((previous) => ({
          load,
          version,
          data: previous?.load === load ? previous.data : undefined,
          error,
        })),
    );
    return () => {
      active = false;
    };
  }, [load, version]);

  const reload = useCallback(() => setVersion((value) => value + 1), []);
  const same = result?.load === load;
  const loading = !same || result.version !== version;
  return {
    data: same ? result.data : undefined,
    error: loading ? undefined : result.error,
    loading,
    reload,
  };
}
