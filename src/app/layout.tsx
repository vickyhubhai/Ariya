import type { Metadata, Viewport } from "next";
import "../index.css";

export const viewport: Viewport = {
  themeColor: "#09090b",
  colorScheme: "dark",
};

export const metadata: Metadata = {
  title: "Ariya — Open-Source Music Player by Astrix",
  description:
    "Ariya by Astrix — Open-source music player with dual-deck crossfade, synced lyrics, audio DSP, and premium glassmorphism UI.",
  metadataBase: new URL("https://ariyamusic.us.ci"),
  alternates: {
    canonical: "/",
  },
  icons: {
    icon: "./assets/logo/ariya-logo.png",
  },
  openGraph: {
    title: "Ariya — Open-Source Music Player by Astrix",
    description:
      "Ariya by Astrix — Open-source music player with dual-deck crossfade, synced lyrics, audio DSP, and premium glassmorphism UI.",
    siteName: "Ariya",
    url: "https://ariyamusic.us.ci/",
    type: "website",
  },
  twitter: {
    card: "summary_large_image",
    title: "Ariya — Open-Source Music Player by Astrix",
    description:
      "Ariya by Astrix — Open-source music player with dual-deck crossfade, synced lyrics, audio DSP, and premium glassmorphism UI.",
  },
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" data-track-accent="1">
      <head>
        <link rel="preconnect" href="https://fonts.googleapis.com" />
        <link
          rel="preconnect"
          href="https://fonts.gstatic.com"
          crossOrigin="anonymous"
        />
        <link
          href="https://fonts.googleapis.com/css2?family=Doto:wght@400;600;700;800&family=JetBrains+Mono:wght@400;500;600&family=Manrope:wght@400;500;600;700&display=swap"
          rel="stylesheet"
        />
      </head>
      <body>{children}</body>
    </html>
  );
}
