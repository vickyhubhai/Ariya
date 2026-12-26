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
  OG_IMAGE_PATH,
  SITE_NAME,
  SITE_URL,
  buildBreadcrumbJsonLd,
} from "../../lib/seo";

const PRIVACY_TITLE = "Privacy Policy — Ariya Music";
const PRIVACY_DESCRIPTION =
  "How the Ariya Music website handles data: no accounts, no server-side storage of personal data, local-only audio processing, and the third-party requests the site makes.";

export const metadata: Metadata = {
  title: PRIVACY_TITLE,
  description: PRIVACY_DESCRIPTION,
  alternates: { canonical: "/privacy" },
  openGraph: {
    title: PRIVACY_TITLE,
    description: PRIVACY_DESCRIPTION,
    siteName: SITE_NAME,
    url: `${SITE_URL}/privacy`,
    type: "website",
    locale: "en_US",
    images: [{ url: OG_IMAGE_PATH, width: 1200, height: 630, alt: "Ariya Music Privacy Policy" }],
  },
  twitter: {
    card: "summary_large_image",
    title: PRIVACY_TITLE,
    description: PRIVACY_DESCRIPTION,
    images: [OG_IMAGE_PATH],
  },
};

export default function PrivacyPage() {
  const breadcrumbJsonLd = buildBreadcrumbJsonLd([
    { name: "Home", path: "/" },
    { name: "Privacy Policy", path: "/privacy" },
  ]);

  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(breadcrumbJsonLd) }}
      />
      <LegalShell
      kicker="Legal"
      title="Privacy Policy"
      updated="Last updated · December 19, 2026"
      otherHref="/terms"
      otherLabel="Terms & Conditions"
    >
      <LegalH2>Overview</LegalH2>
      <LegalP>
        This website (www.ariyamusic.app) is the official showcase and live web
        player for Ariya by Astrix, an open-source music player. The site has
        no user accounts, no sign-up forms, and no server-side storage of
        personal data. This policy explains what is processed in your browser,
        what network requests the site makes, and the choices you have.
      </LegalP>

      <LegalH2>Information processed only in your browser</LegalH2>
      <LegalList>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            Local audio files you add.
          </strong>{" "}
          You can drop up to 5 of your own audio files into the web player
          sandbox. They are decoded and played entirely on your device using
          the browser&apos;s Web Audio API. They are never uploaded to us or
          to any third party, and they exist only for as long as the page
          session keeps them.
        </li>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            Small browser storage (localStorage).
          </strong>{" "}
          The site caches publicly available GitHub release statistics so the
          page loads faster, and remembers which items you ticked in the
          audio add-ons verification checklist. This site does not use
          cookies, advertising trackers, or analytics scripts.
        </li>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            On-device audio processing.
          </strong>{" "}
          Equalizer, crossfeed, crossfade, loudness handling, and spectrum
          visualization all run locally in your browser. Playback preferences
          are applied in the moment and are not sent anywhere.
        </li>
      </LegalList>

      <LegalH2>Network requests this site makes</LegalH2>
      <LegalP>
        Like any website, loading pages involves standard technical requests.
        Depending on how you use the site, your browser may contact:
      </LegalP>
      <LegalList>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            This site&apos;s host
          </strong>{" "}
          — for the page itself and static assets such as cover artwork,
          synced-lyrics (TTML) files, and canvas videos used by the demo
          player.
        </li>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            Apple iTunes lookup API (itunes.apple.com)
          </strong>{" "}
          — only to resolve short preview URLs for bundled demo tracks that
          do not ship a direct audio file.
        </li>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            GitHub public API (api.github.com)
          </strong>{" "}
          — to display public repository statistics such as stars, downloads,
          and the latest release version.
        </li>
        <li>
          <strong className="font-semibold text-[var(--text-primary)]">
            Google Fonts (fonts.googleapis.com / fonts.gstatic.com)
          </strong>{" "}
          — to load the typefaces used across the site.
        </li>
      </LegalList>
      <LegalP>
        These providers receive the usual request data (such as your IP
        address, browser user-agent, and referring page) and handle it under
        their own privacy policies. We do not receive or store that data.
      </LegalP>

      <LegalH2>Audio add-ons</LegalH2>
      <LegalP>
        Ariya supports connecting your own HTTPS audio sources (add-ons)
        inside the Ariya app. When you configure one, audio streams directly
        from that endpoint to your device — Ariya does not proxy, host, or
        see that traffic. Only enable sources you trust and are permitted to
        use.
      </LegalP>

      <LegalH2>Third-party links</LegalH2>
      <LegalP>
        This site links to external services including{" "}
        <LegalLink href="https://play.google.com/store/apps/details?id=com.ariya.music">
          Google Play
        </LegalLink>
        ,{" "}
        <LegalLink href="https://github.com/vickyhubhai/Ariya">GitHub</LegalLink>
        , Discord, Obtainium, and Weblate. Those services are operated by
        their respective owners and have their own privacy policies, which we
        encourage you to review.
      </LegalP>

      <LegalH2>Children</LegalH2>
      <LegalP>
        This website is a general-audience software showcase. It is not
        directed at children under 13 (or the minimum age in your country),
        and we do not knowingly collect personal information from them — in
        fact, the site collects no personal information at all.
      </LegalP>

      <LegalH2>Your choices</LegalH2>
      <LegalList>
        <li>
          Clear this site&apos;s data in your browser settings to remove the
          cached statistics and checklist state stored in localStorage.
        </li>
        <li>
          Use your browser&apos;s tracking-protection or content-blocking
          settings to limit third-party requests described above.
        </li>
        <li>
          Since there are no accounts and no server-side personal data, there
          is nothing for us to export or delete on your behalf.
        </li>
      </LegalList>

      <LegalH2>Changes to this policy</LegalH2>
      <LegalP>
        If the site&apos;s data practices change, we will update this page and
        its &ldquo;Last updated&rdquo; date. Continued use of the site after
        an update means you accept the revised policy.
      </LegalP>

      <LegalH2>Contact</LegalH2>
      <LegalP>
        Questions about privacy can be raised through the project&apos;s{" "}
        <LegalLink href="https://github.com/vickyhubhai/Ariya/issues">
          GitHub issue tracker
        </LegalLink>
        .
      </LegalP>
    </LegalShell>
    </>
  );
}
