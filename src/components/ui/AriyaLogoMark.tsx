/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

const ARIYA_LOGO_SRC = "assets/logo/ariya-logo.png";

export function AriyaLogoMark({ className = "h-7 w-7" }: { className?: string }) {
  return (
    <img
      src={ARIYA_LOGO_SRC}
      alt=""
      aria-hidden="true"
      className={`${className} shrink-0 select-none object-contain`}
    />
  );
}
