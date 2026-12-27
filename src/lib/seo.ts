/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Central SEO, AEO, GEO, and JSON-LD structured data definitions.
 * Only verified facts, official URLs, and codebase-supported features live here.
 */

export const SITE_URL = "https://ariyamusic.app";
export const SITE_NAME = "Ariya Music";
export const BRAND_SHORT_NAME = "Ariya";
export const PUBLISHER_NAME = "Astrix";
export const DEFAULT_LOCALE = "en";
export const ALTERNATE_LOCALES = ["en", "hi"] as const;
export const SITE_TITLE =
  "Ariya Music — Open-Source Music Player with Synced Lyrics & Dual-Deck Crossfade";
export const SITE_DESCRIPTION =
  "Ariya is a free, open-source music player combining YouTube Music and Spotify modes with word-by-word synced lyrics, Dual-Deck crossfade, 15-band EQ, AutoEq, and adaptive glassmorphism UI. No ads, no account required.";
export const OG_IMAGE_PATH = "/assets/og/ariya-og.png";
export const OG_IMAGE_URL = `${SITE_URL}${OG_IMAGE_PATH}`;
export const LOGO_URL = `${SITE_URL}/assets/logo/ariya-logo.png`;

export const OFFICIAL_LINKS = {
  website: SITE_URL,
  playStore: "https://play.google.com/store/apps/details?id=com.ariya.music",
  github: "https://github.com/vickyhubhai/Ariya",
  releases: "https://github.com/vickyhubhai/Ariya/releases/latest",
  issues: "https://github.com/vickyhubhai/Ariya/issues",
  license: "https://github.com/vickyhubhai/Ariya/blob/main/LICENSE",
  discord: "https://discord.gg/RxctvdG8zR",
  instagram: "https://www.instagram.com/iamvicky.root/",
  weblate: "https://hosted.weblate.org/engage/ariya/",
  obtainium:
    "https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/vickyhubhai/Ariya",
} as const;

export const SITE_KEYWORDS = [
  "Ariya Music",
  "Ariya Music Player",
  "Ariya Music App",
  "open-source music player",
  "free music player",
  "synchronized lyrics",
  "word-by-word synced lyrics",
  "YouTube Music player",
  "Spotify mode music player",
  "Dual-Deck crossfade",
  "Android music player",
  "lossless FLAC player",
  "15-band EQ AutoEq",
  "glassmorphism music player",
] as const;

/**
 * Verified FAQ entries matching src/locales/en.json (faq_q1..faq_q6).
 * Only publish factual answers backed by the real Ariya product and codebase.
 */
export const VERIFIED_FAQ_SCHEMA_ITEMS: ReadonlyArray<{
  question: string;
  answer: string;
}> = [
  {
    question: "Is it safe to sign in to Ariya Music?",
    answer:
      "You can search, listen, read lyrics, and download without an account — signing in is only needed to sync your playlists and library. Login opens the official Google or Spotify page in WebView, keeps only your local session token on-device, and never sends credentials anywhere else.",
  },
  {
    question: "Which Ariya APK should I download (arm64 vs universal / FOSS vs GMS)?",
    answer:
      "Get Ariya on Google Play for the official build. For sideloaded variants, pick arm64-v8a — it runs on almost any phone from the last 8 years and keeps the file light. Go with GMS on regular Android with Play Services, or FOSS on de-Googled ROMs like GrapheneOS and LineageOS.",
  },
  {
    question: "Can I stream Lossless or FLAC directly from Spotify in Ariya?",
    answer:
      "No — Spotify streams are locked behind Widevine DRM, so third-party clients cannot pull raw audio from them. In Spotify Mode, Ariya uses Spotify for search and playlists while matching audio via YouTube Music (up to ~256 kbps AAC / Opus), and plays local FLAC files natively.",
  },
  {
    question: "How do I customize visuals or save battery in Ariya?",
    answer:
      "Open the full player and tap the menu icon to toggle Live Background, Immersive Mode, Ambient Glow, and Inline Lyrics. On older devices, open Settings -> Graphics & Performance to reduce blur or background animations.",
  },
  {
    question: "How do I get early updates or help translate Ariya?",
    answer:
      "Grab automated nightly builds from Ariya on GitHub — they install side-by-side without touching your main library. Pull requests are welcome, and you can help translate strings on Hosted Weblate.",
  },
  {
    question: "Is Ariya available on desktop, Android TV, or iOS, and where do I report bugs?",
    answer:
      "Ariya is Android-first with web, Windows, Linux, and macOS builds available on GitHub — with zero ads and zero telemetry. To report a bug, open Settings -> Debug Logs -> Export logs and attach the .txt file to a GitHub Issue.",
  },
];

export function buildHomeJsonLd() {
  return {
    "@context": "https://schema.org",
    "@graph": [
      {
        "@type": "Organization",
        "@id": `${SITE_URL}/#organization`,
        name: SITE_NAME,
        alternateName: ["Ariya", "Ariya by Astrix"],
        url: `${SITE_URL}/`,
        logo: {
          "@type": "ImageObject",
          url: LOGO_URL,
          caption: "Ariya Music logo",
        },
        sameAs: [
          OFFICIAL_LINKS.github,
          OFFICIAL_LINKS.playStore,
          OFFICIAL_LINKS.discord,
          OFFICIAL_LINKS.instagram,
          OFFICIAL_LINKS.weblate,
        ],
      },
      {
        "@type": "WebSite",
        "@id": `${SITE_URL}/#website`,
        url: `${SITE_URL}/`,
        name: SITE_NAME,
        description: SITE_DESCRIPTION,
        inLanguage: "en",
        publisher: {
          "@id": `${SITE_URL}/#organization`,
        },
      },
      {
        "@type": "WebPage",
        "@id": `${SITE_URL}/#webpage`,
        url: `${SITE_URL}/`,
        name: SITE_TITLE,
        description: SITE_DESCRIPTION,
        inLanguage: "en",
        isPartOf: {
          "@id": `${SITE_URL}/#website`,
        },
        about: {
          "@id": `${SITE_URL}/#software`,
        },
        primaryImageOfPage: {
          "@type": "ImageObject",
          url: OG_IMAGE_URL,
          width: 1200,
          height: 630,
        },
      },
      {
        "@type": "SoftwareApplication",
        "@id": `${SITE_URL}/#software`,
        name: SITE_NAME,
        alternateName: "Ariya",
        description: SITE_DESCRIPTION,
        url: `${SITE_URL}/`,
        downloadUrl: OFFICIAL_LINKS.playStore,
        installUrl: OFFICIAL_LINKS.playStore,
        codeRepository: OFFICIAL_LINKS.github,
        license: "https://www.gnu.org/licenses/gpl-3.0.html",
        applicationCategory: "MultimediaApplication",
        applicationSubCategory: "Music Player",
        operatingSystem: "Android 8.0+, Android TV, Wear OS, Windows, macOS, Linux, Web",
        image: OG_IMAGE_URL,
        screenshot: `${SITE_URL}/assets/screenshots/46064.jpg`,
        isAccessibleForFree: true,
        offers: {
          "@type": "Offer",
          price: "0",
          priceCurrency: "USD",
          url: OFFICIAL_LINKS.playStore,
        },
        author: {
          "@id": `${SITE_URL}/#organization`,
        },
        featureList: [
          "YouTube Music and Spotify mode integration",
          "Word-by-word and line-by-line synced lyrics (6+ sources, romaji, TTML)",
          "Dual-Deck crossfade and Automix transitions",
          "15-band equalizer with AutoEq for 8,000+ headphones",
          "Bit-perfect USB DAC passthrough on Android 14+",
          "Lossless HTTPS FLAC Audio Add-ons support",
          "8 customizable Now Playing layouts and adaptive cover colors",
          "Offline downloads, Android Auto, Cast, Listen Together, and 50,000+ live radio stations",
          "Spotify playlist import, Last.fm, ListenBrainz, and Discord Rich Presence",
          "Open-source under GPL-3.0 with no ads and no account required",
        ],
      },
      {
        "@type": "FAQPage",
        "@id": `${SITE_URL}/#faq`,
        mainEntity: VERIFIED_FAQ_SCHEMA_ITEMS.map((item) => ({
          "@type": "Question",
          name: item.question,
          acceptedAnswer: {
            "@type": "Answer",
            text: item.answer,
          },
        })),
      },
    ],
  };
}

export function buildBreadcrumbJsonLd(
  items: ReadonlyArray<{ name: string; path: string }>
) {
  return {
    "@context": "https://schema.org",
    "@type": "BreadcrumbList",
    itemListElement: items.map((item, index) => ({
      "@type": "ListItem",
      position: index + 1,
      name: item.name,
      item: item.path === "/" ? `${SITE_URL}/` : `${SITE_URL}${item.path}`,
    })),
  };
}

/**
 * hreflang alternates for Next.js metadata `alternates.languages`.
 * Default (x-default) points to the English canonical; Hindi variant is /hi/.
 */
export function buildLanguageAlternates() {
  return {
    [DEFAULT_LOCALE]: `${SITE_URL}/`,
    ...Object.fromEntries(
      ALTERNATE_LOCALES.filter((l) => l !== DEFAULT_LOCALE).map((l) => [
        l,
        `${SITE_URL}/${l}/`,
      ])
    ),
    "x-default": `${SITE_URL}/`,
  };
}

/**
 * Organization schema enriched with contactPoint for brand SEO.
 */
export function buildOrganizationJsonLd() {
  return {
    "@context": "https://schema.org",
    "@type": "Organization",
    "@id": `${SITE_URL}/#organization`,
    name: SITE_NAME,
    alternateName: ["Ariya", "Ariya by Astrix"],
    url: `${SITE_URL}/`,
    logo: {
      "@type": "ImageObject",
      url: LOGO_URL,
      caption: "Ariya Music logo",
    },
    contactPoint: {
      "@type": "ContactPoint",
      contactType: "customer support",
      availableIn: ["en", "hi"],
      url: OFFICIAL_LINKS.github,
    },
    sameAs: [
      OFFICIAL_LINKS.github,
      OFFICIAL_LINKS.playStore,
      OFFICIAL_LINKS.discord,
      OFFICIAL_LINKS.instagram,
      OFFICIAL_LINKS.weblate,
    ],
  };
}
