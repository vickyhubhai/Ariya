import { useEffect, useState } from "react";

export interface GithubStats {
  stars: number | null;
  downloads: number | null;
  latestTag: string | null;
  latestReleaseName: string | null;
  latestPublishedAt: string | null;
  latestNotes: string[];
  latestApkSizeLabel: string | null;
}

const CACHE_KEY = "ariya_gh_stats_v2";
const CACHE_TTL_MS = 60 * 60 * 1000;

const EMPTY_STATS: GithubStats = {
  stars: null,
  downloads: null,
  latestTag: null,
  latestReleaseName: null,
  latestPublishedAt: null,
  latestNotes: [],
  latestApkSizeLabel: null,
};

function cleanNoteLine(line: string): string {
  return line
    .replace(/^[-*•]\s+/, "")
    .replace(/\*\*/g, "")
    .replace(/\(?https?:\/\/\S+\)?/g, "")
    .replace(/\s+by\s+@[\w-]+(\s+in)?\s*$/i, "")
    .replace(/\s+in\s*$/i, "")
    .trim();
}

function extractReleaseNotes(body: unknown): string[] {
  if (typeof body !== "string" || !body.trim()) return [];
  return body
    .split("\n")
    .map((l) => l.trim())
    .filter((l) => /^[-*•]\s+/.test(l))
    .map(cleanNoteLine)
    .filter(Boolean)
    .slice(0, 4);
}

function readCachedStats(): GithubStats {
  try {
    const raw = localStorage.getItem(CACHE_KEY);
    if (!raw) return EMPTY_STATS;
    const parsed = JSON.parse(raw);
    if (Date.now() - parsed.ts < CACHE_TTL_MS) {
      return {
        stars: parsed.stars ?? null,
        downloads: parsed.downloads ?? null,
        latestTag: parsed.latestTag ?? null,
        latestReleaseName: parsed.latestReleaseName ?? null,
        latestPublishedAt: parsed.latestPublishedAt ?? null,
        latestNotes: Array.isArray(parsed.latestNotes) ? parsed.latestNotes : [],
        latestApkSizeLabel: parsed.latestApkSizeLabel ?? null,
      };
    }
  } catch {
    // Ignore cache read error
  }
  return EMPTY_STATS;
}

export function useGithubStats(): GithubStats {
  // Start empty so SSR HTML and the first client render match exactly.
  // Seeding from localStorage in the initializer made the client's first
  // paint render cached stat pills the server never rendered (hydration
  // mismatch). The cache is applied after mount in the effect below.
  const [stats, setStats] = useState<GithubStats>(EMPTY_STATS);

  useEffect(() => {
    setStats(readCachedStats());

    let cancelled = false;
    async function load() {
      try {
        const [repoRes, relRes] = await Promise.all([
          fetch("https://api.github.com/repos/vickyhubhai/Ariya"),
          fetch("https://api.github.com/repos/vickyhubhai/Ariya/releases?per_page=100"),
        ]);
        if (!repoRes.ok || !relRes.ok) return;
        const repo = await repoRes.json();
        const releases = await relRes.json();

        const stars =
          typeof repo.stargazers_count === "number" ? repo.stargazers_count : null;
        let downloads = 0;
        let latestTag: string | null = null;
        let latestReleaseName: string | null = null;
        let latestPublishedAt: string | null = null;
        let latestNotes: string[] = [];
        let latestApkSizeLabel: string | null = null;

        if (Array.isArray(releases)) {
          const newest = releases[0];
          if (newest) {
            latestTag = newest.tag_name ?? null;
            latestReleaseName = newest.name ?? newest.tag_name ?? null;
            latestPublishedAt = newest.published_at ?? null;
            latestNotes = extractReleaseNotes(newest.body);
            if (Array.isArray(newest.assets)) {
              const apk =
                newest.assets.find((a: { name?: string }) =>
                  /universal\.apk$/i.test(a.name ?? "")
                ) ||
                newest.assets.find((a: { name?: string }) =>
                  /\.apk$/i.test(a.name ?? "")
                );
              if (apk && typeof apk.size === "number" && apk.size > 0) {
                latestApkSizeLabel = `${(apk.size / 1048576).toFixed(1)} MB`;
              }
            }
          }

          for (const rel of releases) {
            if (Array.isArray(rel.assets)) {
              for (const asset of rel.assets) {
                if (typeof asset.download_count === "number") {
                  downloads += asset.download_count;
                }
              }
            }
          }
        }

        if (!cancelled) {
          const next: GithubStats = {
            stars,
            downloads: downloads > 0 ? downloads : null,
            latestTag,
            latestReleaseName,
            latestPublishedAt,
            latestNotes,
            latestApkSizeLabel,
          };
          setStats(next);
          localStorage.setItem(
            CACHE_KEY,
            JSON.stringify({ ...next, ts: Date.now() })
          );
        }
      } catch {
        // Ignore network errors
      }
    }
    void load();
    return () => {
      cancelled = true;
    };
  }, []);

  return stats;
}
