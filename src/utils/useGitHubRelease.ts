/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * React hook for fetching GitHub release data with loading and error states.
 */

import { useCallback, useEffect, useState } from "react";
import {
  fetchLatestRelease,
  type ReleaseInfo,
} from "./githubRelease";

export interface UseGitHubReleaseReturn {
  release: ReleaseInfo | null;
  loading: boolean;
  error: Error | null;
  refetch: () => Promise<void>;
}

export function useGitHubRelease(): UseGitHubReleaseReturn {
  const [release, setRelease] = useState<ReleaseInfo | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<Error | null>(null);

  const load = useCallback(async (forceRefresh: boolean = false) => {
    setLoading(true);
    setError(null);
    try {
      const data = await fetchLatestRelease(forceRefresh);
      setRelease(data);
    } catch (err) {
      setError(
        err instanceof Error ? err : new Error(String(err))
      );
      setRelease(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  return { release, loading, error, refetch: load };
}
