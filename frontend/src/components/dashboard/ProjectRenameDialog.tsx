import { useEffect, useId, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import './ProjectRenameDialog.css'

interface Props {
  initialName: string
  onClose: () => void
  onSave: (name: string) => Promise<void>
}

const MAX_NAME_LENGTH = 100

export default function ProjectRenameDialog({ initialName, onClose, onSave }: Props) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const inputRef = useRef<HTMLInputElement>(null)
  const titleId = useId()
  const errorId = useId()
  const [name, setName] = useState(initialName)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    const dialog = dialogRef.current
    dialog?.showModal()
    inputRef.current?.select()
    return () => dialog?.close()
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving) return
    const newName = name.trim()
    if (!newName || newName.length > MAX_NAME_LENGTH) {
      setError('Введите название от 1 до 100 символов')
      return
    }

    setSaving(true)
    setError('')
    try {
      await onSave(newName)
      onClose()
    } catch {
      setError('Не удалось переименовать проект. Попробуйте ещё раз.')
      setSaving(false)
    }
  }

  return (
    <dialog
      className="project-rename"
      ref={dialogRef}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault()
        if (!saving) onClose()
      }}
    >
      <form className="project-rename__form" onSubmit={submit}>
        <h2 id={titleId}>Переименовать проект</h2>
        <label className="project-rename__label">
          Название проекта
          <input
            ref={inputRef}
            value={name}
            maxLength={MAX_NAME_LENGTH}
            disabled={saving}
            aria-describedby={error ? errorId : undefined}
            onChange={(event) => {
              setName(event.target.value)
              setError('')
            }}
          />
        </label>
        {error && <p className="project-rename__error" id={errorId} role="alert">{error}</p>}
        <div className="project-rename__actions">
          <button type="button" disabled={saving} onClick={onClose}>Отмена</button>
          <button className="project-rename__submit" type="submit" disabled={saving}>
            {saving ? 'Сохраняем…' : 'Сохранить'}
          </button>
        </div>
      </form>
    </dialog>
  )
}
