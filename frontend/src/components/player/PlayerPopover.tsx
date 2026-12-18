import { useEffect, useRef, useState, type ReactNode } from 'react'

interface Props {
  label: string
  trigger: ReactNode
  active: boolean
  disabled: boolean
  children: ReactNode
  onReset: () => void
  onEnable?: () => void
}

export default function PlayerPopover({ label, trigger, active, disabled, children, onReset, onEnable }: Props) {
  const root = useRef<HTMLDivElement>(null)
  const [open, setOpen] = useState(false)

  useEffect(() => {
    if (!open) return
    root.current?.querySelector<HTMLElement>('[role="dialog"]')?.focus()
    const dismiss = (event: Event) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', dismiss)
    document.addEventListener('focusin', dismiss)
    return () => {
      document.removeEventListener('pointerdown', dismiss)
      document.removeEventListener('focusin', dismiss)
    }
  }, [open])

  return (
    <div
      className="workspace__popover"
      ref={root}
      onKeyDown={(event) => {
        if (event.key === 'Escape') setOpen(false)
      }}
    >
      <button
        type="button"
        className="workspace__pill"
        disabled={disabled}
        aria-label={label}
        aria-haspopup="dialog"
        aria-expanded={open}
        data-active={active}
        onClick={() => setOpen(!open)}
      >
        {trigger}
      </button>
      {open && (
        <div className="workspace__popup" role="dialog" aria-label={label} tabIndex={-1}>
          {children}
          <div className="workspace__actions" onClick={() => setOpen(false)}>
            {active && <button type="button" onClick={onReset}>Сброс</button>}
            <button type="button" onClick={onEnable}>ок</button>
          </div>
        </div>
      )}
    </div>
  )
}
