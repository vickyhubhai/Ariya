/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

interface DotSliderProps {
  id: string;
  label: string;
  value: number;
  min: number;
  max: number;
  step?: number;
  unit?: string;
  onChange: (value: number) => void;
}

export function DotSlider({
  id,
  label,
  value,
  min,
  max,
  step = 0.5,
  unit = "dB",
  onChange,
}: DotSliderProps) {
  const formatted = `${value > 0 ? "+" : ""}${value.toFixed(1)} ${unit}`;

  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex items-center justify-between text-xs">
        <label
          htmlFor={id}
          className="font-mono tracking-wider text-[var(--text-secondary)] uppercase"
        >
          {label}
        </label>
        <span className="font-mono tabular-nums text-[var(--text-primary)]">
          {formatted}
        </span>
      </div>
      <input
        id={id}
        type="range"
        min={min}
        max={max}
        step={step}
        value={value}
        onChange={(e) => onChange(parseFloat(e.target.value))}
        className="ariya-slider"
      />
    </div>
  );
}
