import { useId, useLayoutEffect, useRef, useState } from 'react'
import type { ProjectListItem } from '../../types'
import './ProjectCard.css'
import playIcon from '../../assets/play-icon.svg'
import deleteIcon from '../../assets/delete-icon.svg'
import retryIcon from '../../assets/retry-icon.svg'

function formatDuration(sec: number | null): string {
  if (sec === null) return '-'
  const m = Math.floor(sec / 60)
  const s = Math.floor(sec % 60)
  return `${m}:${String(s).padStart(2, '0')}`
}

function stemsLabel(model: ProjectListItem['model']): string {
  return model === 'htdemucs_6s' ? '6 стемов' : '4 стема'
}

function formatCreated(iso: string): string {
  const min = Math.floor((Date.now() - new Date(iso).getTime()) / 60000)
  if (min < 1) return 'Только что'
  if (min < 60) return `${min} мин назад`
  const h = Math.floor(min / 60)
  if (h < 24) return `${h} ч назад`
  return new Date(iso).toLocaleDateString('ru-RU')
}

interface Props {
  project: ProjectListItem
  onRename: (name: string) => Promise<void>
  onOpen: (id: string) => void
  onDelete: (id: string) => void
  onRetry: (id: string) => void
}

export default function ProjectCard({ project, onOpen, onDelete, onRetry, onRename }: Props) {
  const { status } = project
  const nameCharacters = Array.from(project.name)
  const isNameTruncated = nameCharacters.length > 13
  const displayName = isNameTruncated ? nameCharacters.slice(0, 10).join('') + '...' : project.name
  const [draft, setDraft] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [nameError, setNameError] = useState('')
  const editor = useRef<HTMLInputElement>(null)
  const title = useRef<HTMLButtonElement>(null)
  const returnFocus = useRef(false)
  const errorId = useId()
  const editing = draft !== null

  useLayoutEffect(() => {
    if (editing) {
      editor.current?.focus()
      editor.current?.select()
    } else if (returnFocus.current) {
      returnFocus.current = false
      title.current?.focus()
    }
  }, [editing])

  function finishEditing(focusTitle: boolean) {
    returnFocus.current = focusTitle && document.activeElement === editor.current
    setNameError('')
    setDraft(null)
  }

  async function saveName(focusTitle: boolean) {
    if (draft === null || saving) return
    const name = draft.trim()
    if (!name || name.length > 100) {
      setNameError('Введите название от 1 до 100 символов')
      return
    }
    if (name === project.name) {
      finishEditing(focusTitle)
      return
    }

    setSaving(true)
    setNameError('')
    try {
      await onRename(name)
      finishEditing(focusTitle)
    } catch {
      setNameError('Не удалось сохранить название. Попробуйте ещё раз.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <article className="card">
      <div
        className={`card__body ${status === 'ready' ? 'card__body--clickable' : ''}`}
        onClick={() => !editing && status === 'ready' && onOpen(project.id)}
      >
        <h3 className={`card__name card__heading ${editing ? 'card__heading--editing' : 'tooltip-anchor'}`}>
          {draft === null ? (
            <button
              ref={title}
              className="card__rename-trigger"
              type="button"
              aria-label={isNameTruncated ? project.name : undefined}
              title={isNameTruncated ? undefined : 'Дважды нажмите, чтобы переименовать проект'}
              onClick={(event) => {
                event.stopPropagation()
                if (event.detail === 0) setDraft(project.name)
              }}
              onDoubleClick={(event) => {
                event.preventDefault()
                event.stopPropagation()
                setDraft(project.name)
              }}
            >
              {displayName}
            </button>
          ) : (
            <input
              ref={editor}
              className="card__name-input"
              aria-label="Название проекта"
              aria-describedby={nameError ? errorId : undefined}
              aria-busy={saving}
              maxLength={100}
              readOnly={saving}
              value={draft}
              onChange={(event) => {
                setNameError('')
                setDraft(event.target.value)
              }}
              onClick={(event) => event.stopPropagation()}
              onBlur={() => { void saveName(false) }}
              onKeyDown={(event) => {
                if (event.nativeEvent.isComposing) return
                if (event.key === 'Enter') {
                  event.preventDefault()
                  void saveName(true)
                }
                if (event.key === 'Escape' && !saving) {
                  event.preventDefault()
                  finishEditing(true)
                }
              }}
            />
          )}
          {!editing && isNameTruncated && (
            <span className="app-tooltip" aria-hidden="true">{project.name}</span>
          )}
        </h3>
        {nameError && <p className="card__name-error" id={errorId} role="alert">{nameError}</p>}

        {status === 'ready' && <p className="card__meta">{formatDuration(project.duration_sec)}</p>}
        {status === 'processing' && (
          <>
            <p className="card__meta">-</p>
            <p className="card__state">В обработке</p>
            <div className="card__progress"><div className="card__progress-bar" /></div>
          </>
        )}
        {status === 'error' && (
          <>
            <p className="card__meta">-</p>
            <p className="card__state card__state--error" title={project.error_message ?? ''}>
              Ошибка
            </p>
          </>
        )}

        <div className="card__footer">
          <span className="card__badge">{stemsLabel(project.model)}</span>
          <div className="card__actions">
            {status === 'error' && (
              <button
                className="card__icon card__icon--bare"
                type="button"
                title="Повторить"
                onClick={(e) => { e.stopPropagation(); onRetry(project.id) }}
              >
                <img src={retryIcon} alt="Повторить" width={27} height={27} />
              </button>
            )}
            {status === 'ready' && (
              <button
                className="card__icon card__icon--play"
                type="button"
                title="Открыть"
                onClick={(e) => { e.stopPropagation(); onOpen(project.id) }}
              >
                <img src={playIcon} alt="Открыть" width={18} height={18} />
              </button>
            )}
            <button
              className="card__icon"
              type="button"
              title="Удалить"
              onClick={(e) => { e.stopPropagation(); onDelete(project.id) }}
            >
              <img src={deleteIcon} alt="Удалить" width={26} height={26} />
            </button>
          </div>
        </div>
      </div>

      <p className="card__date">{formatCreated(project.created_at)}</p>
    </article>
  )
}
