import { useRef, useState } from 'react'
import type { SpeedRampConfig } from '../../types'

const defaults: SpeedRampConfig = {
  repeats_to_speedup: 3,
  step_percent: 5,
  max_percent: 150,
}

const fields = [
  { key: 'repeats_to_speedup', label: 'Повторов до ускорения', min: 1, max: 10, suffix: '' },
  { key: 'step_percent', label: 'Прибавка к скорости', min: 2, max: 25, suffix: '%' },
  { key: 'max_percent', label: 'Предел скорости', min: 100, max: 150, suffix: '%' },
] as const

interface Props {
  config: SpeedRampConfig | null
  disabled: boolean
  onChange: (config: SpeedRampConfig | null) => void
}

export default function SpeedRampPopup({ config, disabled, onChange }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [draft, setDraft] = useState(defaults)

  const apply = (value: SpeedRampConfig | null) => {
    onChange(value)
    dialog.current?.close()
  }

  return (
    <>
      <button
        className={config ? 'workspace__button workspace__button--active' : 'workspace__button'}
        type="button"
        disabled={disabled}
        aria-haspopup="dialog"
        onClick={() => {
          setDraft(config ?? defaults)
          dialog.current?.showModal()
        }}
      >
        Speed up
      </button>

      <dialog className="workspace__popup" ref={dialog} aria-label="Speed up">
        <form onSubmit={(event) => {
          event.preventDefault()
          apply(draft)
        }}>
          {fields.map(({ key, label, min, max, suffix }) => (
            <label key={key}>
              {label}: {draft[key]}{suffix}
              <input
                type="range"
                min={min}
                max={max}
                value={draft[key]}
                onChange={(event) => {
                  const value = event.currentTarget.valueAsNumber
                  setDraft((current) => ({ ...current, [key]: value }))
                }}
              />
            </label>
          ))}
          <div className="modal__actions">
            {config && (
              <button className="modal__btn" type="button" onClick={() => apply(null)}>
                Выключить
              </button>
            )}
            <button className="modal__btn" type="button" onClick={() => dialog.current?.close()}>
              Закрыть
            </button>
            <button className="modal__btn" type="submit">Применить</button>
          </div>
        </form>
      </dialog>
    </>
  )
}
