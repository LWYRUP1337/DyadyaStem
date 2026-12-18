interface Props {
  label: string
  value: number
  min?: number
  max?: number
  step?: number
  disabled?: boolean
  onChange: (value: number) => void
}

export default function Slider({ label, value, min = 0, max = 1, step = 0.01, disabled, onChange }: Props) {
  const fill = ((value - min) / (max - min)) * 100
  return (
    <input
      className="workspace__slider"
      type="range"
      aria-label={label}
      min={min}
      max={max}
      step={step}
      value={value}
      disabled={disabled}
      style={{ backgroundImage: `linear-gradient(to right, var(--slider-fill, var(--color-accent)) ${fill}%, #737373 ${fill}%)` }}
      onChange={(event) => onChange(event.currentTarget.valueAsNumber)}
    />
  )
}
