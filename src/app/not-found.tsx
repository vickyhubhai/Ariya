/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { Metadata } from "next";
import { LegalLink, LegalP, LegalShell } from "../components/ui/LegalShell";

export const metadata: Metadata = {
  title: "Page Not Found — Ariya Music",
  description: "The requested page on Ariya Music could not be found.",
  robots: {
    index: false,
    follow: true,
  },
};

export default function NotFound() {
  return (
    <LegalShell
      kicker="404 · Not Found"
      title="This track isn't in the queue."
      updated="Ariya Music"
      otherHref="/about"
      otherLabel="About Ariya"
    >
      <LegalP>
        The page you&apos;re looking for doesn&apos;t exist or may have moved.
        Head back to the{" "}
        <LegalLink href="/">Ariya Music live web player</LegalLink>, read{" "}
        <LegalLink href="/about">About Ariya</LegalLink>, or check the{" "}
        <LegalLink href="https://github.com/vickyhubhai/Ariya/releases/latest">
          latest releases on GitHub
        </LegalLink>
        .
      </LegalP>
    </LegalShell>
  );
}
