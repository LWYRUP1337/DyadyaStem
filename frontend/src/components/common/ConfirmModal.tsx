import { useEffect } from 'react'
import './ConfirmModal.css'

interface Props {
  title: string
  text?: string
  confirmLabel?: string
  onConfirm: () => void
  onCancel: () => void
}

export default function ConfirmModal({
  title,
  text,
  confirmLabel = 'Удалить',
  onConfirm,
  onCancel,
}: Props) {
  // Esc закрывает окно
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onCancel()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onCancel])

  return (
    <div className="modal" onClick={onCancel}>
      <div className="modal__box" onClick={(e) => e.stopPropagation()}>
        <h3 className="modal__title">{title}</h3>
        {text && <p className="modal__text">{text}</p>}
        <div className="modal__actions">
          <button className="modal__btn" type="button" onClick={onCancel}>
            Отмена
          </button>
          <button className="modal__btn modal__btn--danger" type="button" onClick={onConfirm}>
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  )
}