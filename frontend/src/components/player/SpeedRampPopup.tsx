import type { SpeedRampConfig } from '../../types'
import PlayerIcon from './PlayerIcon'
import PlayerPopover from './PlayerPopover'
import Slider from './Slider'

const defaults: SpeedRampConfig = {
  repeats_to_speedup: 3,
  step_percent: 5,
  max_percent: 150,
}

const fields = [
  { key: 'step_percent', label: 'Шаг повышения скорости', min: 2, max: 25 },
  { key: 'max_percent', label: 'Максимальная скорость', min: 100, max: 150 },
] as const

interface Props {
  config: SpeedRampConfig | null
  disabled: boolean
  onChange: (config: SpeedRampConfig | null) => void
}

export default function SpeedRampPopup({ config, disabled, onChange }: Props) {
  const values = config ?? defaults
  const repeats = values.repeats_to_speedup

  return (
    <PlayerPopover
      label="Speed Ramp"
      trigger={<><PlayerIcon name="bolt" />speed up</>}
      disabled={disabled}
      active={!!config}
      onReset={() => onChange(null)}
      onEnable={config ? undefined : () => onChange(defaults)}
    >
      <div>
        Число циклов до ускорения:
        <div className="workspace__repeats">
          <output>{repeats}</output>
          <button
            type="button"
            aria-label="Добавить цикл"
            disabled={repeats === 10}
            onClick={() => onChange({ ...values, repeats_to_speedup: repeats + 1 })}
          >+</button>
          <button
            type="button"
            aria-label="Убрать цикл"
            disabled={repeats === 1}
            onClick={() => onChange({ ...values, repeats_to_speedup: repeats - 1 })}
          >−</button>
        </div>
      </div>
      {fields.map(({ key, label, min, max }) => (
        <label key={key}>
          {label}:
          <Slider
            label={label}
            min={min}
            max={max}
            step={1}
            value={values[key]}
            onChange={(value) => onChange({ ...values, [key]: value })}
          />
          <span>{key === 'step_percent' && '+'}{values[key]}%</span>
        </label>
      ))}
    </PlayerPopover>
  )
}
