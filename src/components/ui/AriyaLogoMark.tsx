/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

const ARIYA_LOGO_SRC = "assets/logo/ariya-logo.webp";

export function AriyaLogoMark({ className = "h-7 w-7" }: { className?: string }) {
  return (
    <img
      src={ARIYA_LOGO_SRC}
      alt=""
      width={28}
      height={28}
      decoding="async"
      aria-hidden="true"
      className={`${className} shrink-0 select-none object-contain`}
    />
  );
}
