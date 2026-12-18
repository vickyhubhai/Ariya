/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

interface GooFilterDefsProps {
  id: string;
}

/**
 * Shared hidden SVG metaball filter for GooSwitch liquid droplet stretching.
 * Mounted once per menu instance with a unique id to avoid DOM ID collisions.
 */
export function GooFilterDefs({ id }: GooFilterDefsProps) {
  return (
    <svg
      aria-hidden="true"
      className="pointer-events-none absolute -top-[9999px] left-0"
      width="0"
      height="0"
    >
      <defs>
        <filter id={id} x="-25%" y="-25%" width="150%" height="150%">
          <feGaussianBlur in="SourceGraphic" stdDeviation="3.1" result="blur" />
          <feColorMatrix
            in="blur"
            mode="matrix"
            values="1 0 0 0 0  0 1 0 0 0  0 0 1 0 0  0 0 0 22 -9"
            result="goo"
          />
          <feComposite in="SourceGraphic" in2="goo" operator="atop" />
        </filter>
      </defs>
    </svg>
  );
}

interface GooSwitchIndicatorProps {
  checked: boolean;
  filterId: string;
}

/**
 * Direct port of the Elastic Goo metaball switch:
 * primary spring droplet + trailing elastic tail droplet (0.03s delay, scale 0.88)
 * fused via SVG feGaussianBlur + feColorMatrix goo filter, plus central LED dot.
 */
export function GooSwitchIndicator({
  checked,
  filterId,
}: GooSwitchIndicatorProps) {
  return (
    <span
      aria-hidden="true"
      className="relative inline-block h-[30px] w-[56px] shrink-0 rounded-[var(--radius-full)] p-[3px] transition-all duration-300"
      style={{
        background: checked ? "var(--goo-track-on)" : "var(--goo-track-off)",
        boxShadow: checked
          ? "inset 0 0 0 1px var(--goo-track-ring-on), 0 6px 18px -5px var(--goo-track-shadow-on)"
          : "inset 0 0 0 1px var(--border-strong)",
      }}
    >
      {/* Goo Liquid Container with SVG Metaball Filter */}
      <span
        className="absolute inset-0 block overflow-hidden rounded-[var(--radius-full)]"
        style={{ filter: `url(#${filterId})` }}
      >
        {/* Primary anchored droplet */}
        <span
          className="absolute top-[5px] block h-[20px] w-[20px] rounded-[var(--radius-full)]"
          style={{
            left: checked ? 31 : 5,
            background: checked ? "var(--accent)" : "var(--goo-knob-off)",
            transition:
              "left 0.46s var(--spring-elastic), background-color 0.3s ease",
          }}
        />
        {/* Trailing secondary droplet creating the elastic liquid tail */}
        <span
          className="absolute top-[6px] block h-[18px] w-[18px] rounded-[var(--radius-full)] opacity-90"
          style={{
            left: checked ? 32 : 6,
            background: checked ? "var(--accent)" : "var(--goo-knob-off)",
            transform: "scale(0.88)",
            transition:
              "left 0.64s var(--spring-goo-tail) 0.03s, background-color 0.3s ease",
          }}
        />
      </span>

      {/* Core tactile LED dot centered in the knob */}
      <span
        className="pointer-events-none absolute top-[10px] z-10 flex h-[10px] w-[10px] items-center justify-center rounded-[var(--radius-full)]"
        style={{
          left: checked ? 36 : 10,
          transition: "left 0.46s var(--spring-elastic)",
        }}
      >
        <span
          className="block h-[4.5px] w-[4.5px] rounded-[var(--radius-full)] transition-all duration-200"
          style={{
            background: checked ? "var(--goo-led-on)" : "var(--goo-led-off)",
            boxShadow: checked ? "0 0 6px var(--goo-led-on)" : "none",
          }}
        />
      </span>
    </span>
  );
}
