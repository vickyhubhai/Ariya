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

const TERMS_TITLE = "Terms & Conditions — Ariya Music";
const TERMS_DESCRIPTION =
  "Terms of use for the Ariya Music website and live web player: open-source GPL-3.0 licensing, acceptable use, third-party content and add-ons, and liability limits.";

export const metadata: Metadata = {
  title: TERMS_TITLE,
  description: TERMS_DESCRIPTION,
  alternates: { canonical: "/terms" },
  openGraph: {
    title: TERMS_TITLE,
    description: TERMS_DESCRIPTION,
    siteName: SITE_NAME,
    url: `${SITE_URL}/terms`,
    type: "website",
    locale: "en_US",
    images: [{ url: OG_IMAGE_PATH, width: 1200, height: 630, alt: "Ariya Music Terms & Conditions" }],
  },
  twitter: {
    card: "summary_large_image",
    title: TERMS_TITLE,
    description: TERMS_DESCRIPTION,
    images: [OG_IMAGE_PATH],
  },
};

export default function TermsPage() {
  const breadcrumbJsonLd = buildBreadcrumbJsonLd([
    { name: "Home", path: "/" },
    { name: "Terms & Conditions", path: "/terms" },
  ]);

  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(breadcrumbJsonLd) }}
      />
      <LegalShell
      kicker="Legal"
      title="Terms & Conditions"
      updated="Last updated · December 19, 2026"
      otherHref="/privacy"
      otherLabel="Privacy Policy"
    >
      <LegalH2>Acceptance of these terms</LegalH2>
      <LegalP>
        By accessing this website (www.ariyamusic.app) — the official showcase
        and live web player for Ariya by Astrix — you agree to these Terms
        &amp; Conditions. If you do not agree, please do not use the site.
      </LegalP>

      <LegalH2>The service</LegalH2>
      <LegalP>
        Ariya is an open-source music player with a dual-deck crossfade
        engine, synced lyrics, audio DSP tools, and a browser-based demo
        player. Features, demo content, and availability may change,
        suspend, or be discontinued at any time without notice.
      </LegalP>

      <LegalH2>Open-source license</LegalH2>
      <LegalP>
        The Ariya software is free software released under the{" "}
        <LegalLink href="https://github.com/vickyhubhai/Ariya/blob/main/LICENSE">
          GNU General Public License v3.0 (GPL-3.0)
        </LegalLink>
        . You may use, study, share, and modify it under that license,
        including keeping derivative works under GPL-3.0 and crediting the
        original author. The GPL does not grant rights to the Ariya or
        Astrix names, logos, or branding — those remain trademarks of their
        respective owners.
      </LegalP>

      <LegalH2>&ldquo;As is&rdquo; — no warranty</LegalH2>
      <LegalP>
        The website, web player, and software are provided &ldquo;as is&rdquo;
        and &ldquo;as available&rdquo;, without warranty of any kind, express
        or implied, including fitness for a particular purpose, accuracy, or
        uninterrupted availability. To the maximum extent permitted by law,
        the Ariya project and its contributors are not liable for any loss or
        damage arising from use of the site or software, including playback
        interruptions or loss of in-browser data such as locally added files
        and cached preferences.
      </LegalP>

      <LegalH2>Your responsibilities</LegalH2>
      <LegalList>
        <li>
          You are solely responsible for any audio files, lyrics, or other
          content you add to the player, and for ensuring you have the legal
          right to use them (for example, your own recordings or files you
          are licensed to play).
        </li>
        <li>
          Do not use Ariya or this site to infringe copyright or any other
          intellectual-property rights, or for any unlawful purpose.
        </li>
        <li>
          Music, artwork, lyrics, and recordings referenced by the demo
          player belong to their respective rights holders. Short demo
          previews are resolved via Apple&apos;s iTunes services and remain
          subject to Apple&apos;s terms.
        </li>
      </LegalList>

      <LegalH2>Third-party add-ons and external links</LegalH2>
      <LegalP>
        Ariya can connect to HTTPS audio add-ons that you configure yourself.
        Those sources are third-party services: we do not control, endorse,
        or take responsibility for them, their content, or their
        availability. Only connect sources you trust and are authorized to
        use, and at your own risk. The same applies to external links from
        this site, including Google Play, GitHub, Discord, Obtainium, and
        Weblate.
      </LegalP>

      <LegalH2>Acceptable use</LegalH2>
      <LegalList>
        <li>Use the site for its intended purpose: exploring and trying Ariya.</li>
        <li>
          Do not attempt to disrupt the site, interfere with other users, or
          misuse the open-source repository (for example, spam issues or
          pull requests).
        </li>
        <li>
          Respect the licenses and terms of any third-party content or
          services you access through Ariya.
        </li>
      </LegalList>

      <LegalH2>Limitation of liability</LegalH2>
      <LegalP>
        To the maximum extent permitted by applicable law, in no event will
        the Ariya project, Astrix, or its contributors be liable for any
        indirect, incidental, special, or consequential damages arising out
        of or in connection with your use of this site or the software, even
        if advised of the possibility of such damages.
      </LegalP>

      <LegalH2>Changes to these terms</LegalH2>
      <LegalP>
        We may update these Terms &amp; Conditions from time to time. Updates
        take effect when posted on this page with a revised &ldquo;Last
        updated&rdquo; date. Continued use of the site after an update means
        you accept the revised terms.
      </LegalP>

      <LegalH2>Contact</LegalH2>
      <LegalP>
        Questions about these terms can be raised through the project&apos;s{" "}
        <LegalLink href="https://github.com/vickyhubhai/Ariya/issues">
          GitHub issue tracker
        </LegalLink>
        .
      </LegalP>
    </LegalShell>
    </>
  );
}
