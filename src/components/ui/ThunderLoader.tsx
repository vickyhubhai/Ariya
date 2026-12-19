/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Thunder loading indicator. Reuses the project's existing lightning-bolt
 * geometry (splashShapes SHAPE_SVG_PATHS.lightning, 100x100 viewBox) so the
 * loader matches the Constellation Intro's thunder identity. Animation is a
 * transform/opacity flicker defined in index.css (.ariya-thunder-loader)
 * and is disabled under prefers-reduced-motion.
 */

interface ThunderLoaderProps {
  className?: string;
  label?: string;
}

export function ThunderLoader({
  className = "h-6 w-6",
  label = "Loading",
}: ThunderLoaderProps) {
  return (
    <svg
      viewBox="0 0 100 100"
      role="img"
      aria-label={label}
      className={`ariya-thunder-loader shrink-0 ${className}`}
    >
      <path
        d="M72 0 L24 52 L54 52 L28 100 L76 48 L46 48 Z"
        fill="currentColor"
      />
    </svg>
  );
}
