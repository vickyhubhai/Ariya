/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { Metadata } from "next";
import {
  LegalH2,
  LegalLink,
  LegalList,
  LegalP,
  LegalShell,
} from "../../components/ui/LegalShell";
import {
  OFFICIAL_LINKS,
  OG_IMAGE_PATH,
  SITE_NAME,
  SITE_URL,
  buildBreadcrumbJsonLd,
} from "../../lib/seo";

const ABOUT_TITLE = "About Ariya Music — Open-Source Hybrid Music Player";
const ABOUT_DESCRIPTION =
  "Learn about Ariya Music by Astrix: a free, open-source GPL-3.0 music player combining YouTube Music and Spotify modes, word-by-word synced lyrics, Dual-Deck crossfade, 15-band EQ, and lossless add-ons.";

export const metadata: Metadata = {
  title: ABOUT_TITLE,
  description: ABOUT_DESCRIPTION,
  alternates: { canonical: "/about" },
  openGraph: {
    title: ABOUT_TITLE,
    description: ABOUT_DESCRIPTION,
    siteName: SITE_NAME,
    url: `${SITE_URL}/about`,
    type: "website",
    locale: "en_US",
    images: [
      {
        url: OG_IMAGE_PATH,
        width: 1200,
        height: 630,
        alt: "About Ariya Music",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title: ABOUT_TITLE,
    description: ABOUT_DESCRIPTION,
    images: [OG_IMAGE_PATH],
  },
};

export default function AboutPage() {
  const breadcrumbJsonLd = buildBreadcrumbJsonLd([
    { name: "Home", path: "/" },
    { name: "About", path: "/about" },
  ]);

  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(breadcrumbJsonLd) }}
      />
      <LegalShell
        kicker="About"
        title="About Ariya Music"
        updated="Open-Source · GNU GPL-3.0 · No Ads"
        otherHref="/"
        otherLabel="Try Live Web Player"
      >
        <LegalH2>What is Ariya Music?</LegalH2>
        <LegalP>
          Ariya Music (also known as Ariya by Astrix) is a free, open-source
          hybrid music player that brings YouTube Music and Spotify workflows
          under one roof. It is built for listeners who want smooth Dual-Deck
          crossfade, word-by-word synchronized lyrics, deep audio tuning, and a
          clean glassmorphism interface that adapts to your album cover art —
          with zero ads and no required account.
        </LegalP>

        <LegalH2>Core verified features</LegalH2>
        <LegalList>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">
              YouTube Music &amp; Spotify modes:
            </strong>{" "}
            Switch between both ecosystems inside one app. In Spotify Mode,
            Ariya uses Spotify for search and playlists while matching audio via
            YouTube Music (up to ~256 kbps AAC / Opus), and plays local FLAC
            files natively.
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">
              Word-by-word synced lyrics:
            </strong>{" "}
            Lyrics from 6+ sources with romaji, soft depth blur, TTML parsing,
            and one-tap seeking directly to any line.
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">
              Audio engine &amp; DSP:
            </strong>{" "}
            Dual-Deck crossfade and Automix, 15-band EQ with AutoEq profiles for
            8,000+ headphones, loudness normalization, bit-perfect USB DAC
            passthrough on Android 14+, and user-configured HTTPS FLAC add-ons.
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">
              Customizable Now Playing layouts:
            </strong>{" "}
            Choose from Classic, Vinyl Disc, Cassette Deck, Ambient Halo,
            Polaroid, Minimal, Immersive Bleed, and Lyrics First looks.
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">
              Ecosystem &amp; social tools:
            </strong>{" "}
            Listen Together (encrypted room code sync), 50,000+ live radio
            stations, podcasts with resume memory, offline downloads, Android
            Auto, Cast, smart playlists, Spotify import, Last.fm, ListenBrainz,
            Discord Rich Presence, sleep timer, song recognition, daily mixes,
            replay stories, and Subsonic/local library support.
          </li>
        </LegalList>

        <LegalH2>Supported platforms</LegalH2>
        <LegalList>
          <li>Android 8.0+ phones (Google Play and direct GitHub APKs: arm64-v8a / universal, GMS / FOSS)</li>
          <li>Android TV &amp; Google TV</li>
          <li>Windows, macOS, and Linux builds via GitHub Releases</li>
          <li>Wear OS builds via GitHub Releases</li>
          <li>Browser-based live demo player with local audio sandbox (up to 5 tracks) at www.ariyamusic.app</li>
        </LegalList>

        <LegalH2>Privacy &amp; open source</LegalH2>
        <LegalP>
          Ariya is licensed under the GNU General Public License v3.0 (GPL-3.0).
          You can search, listen, read lyrics, and download without signing in.
          Optional login opens the official Google or Spotify page in WebView
          and stores only your local session token on-device. The Ariya website
          contains no ads, no trackers, and processes local audio files strictly
          inside your browser. Read the{" "}
          <LegalLink href="/privacy">Privacy Policy</LegalLink> or{" "}
          <LegalLink href="/terms">Terms &amp; Conditions</LegalLink> for full
          details.
        </LegalP>

        <LegalH2>Official links</LegalH2>
        <LegalList>
          <li>
            Website: <LegalLink href={OFFICIAL_LINKS.website}>www.ariyamusic.app</LegalLink>
          </li>
          <li>
            Google Play:{" "}
            <LegalLink href={OFFICIAL_LINKS.playStore}>
              com.ariya.music
            </LegalLink>
          </li>
          <li>
            Source code &amp; issues:{" "}
            <LegalLink href={OFFICIAL_LINKS.github}>
              github.com/vickyhubhai/Ariya
            </LegalLink>
          </li>
          <li>
            Latest releases:{" "}
            <LegalLink href={OFFICIAL_LINKS.releases}>
              GitHub Releases
            </LegalLink>
          </li>
          <li>
            Community:{" "}
            <LegalLink href={OFFICIAL_LINKS.discord}>Discord</LegalLink> ·{" "}
            <LegalLink href={OFFICIAL_LINKS.instagram}>@iamvicky.root</LegalLink>
          </li>
          <li>
            Translations:{" "}
            <LegalLink href={OFFICIAL_LINKS.weblate}>Hosted Weblate</LegalLink>
          </li>
        </LegalList>
      </LegalShell>
    </>
  );
}
