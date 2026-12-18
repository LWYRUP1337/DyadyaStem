import { useEffect, useState } from 'react'
import type { FragmentListItem } from '../../types'
import { getFragments, renameFragment, deleteFragment } from '../../api/fragments'
import './FragmentsSidebar.css'
import ConfirmModal from '../common/ConfirmModal'

function formatTime(sec: number): string {
  const m = Math.floor(sec / 60)
  const s = Math.floor(sec % 60)
  return `${m}:${String(s).padStart(2, '0')}`
}

interface Props {
  projectId: string
  /** null = «Общий черновик», иначе id фрагмента */
  onOpen: (fragmentId: string | null) => void
  onClose?: () => void
  onDeleted?: (fragmentId: string) => void
  activeId?: string | null
  refreshKey?: number
  busy?: boolean
}

export default function FragmentsSidebar({
  projectId, onOpen, onClose, onDeleted, activeId = null, refreshKey = 0, busy = false,
}: Props) {
  const [items, setItems] = useState<FragmentListItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [editingId, setEditingId] = useState<string | null>(null)
  const [deleteId, setDeleteId] = useState<string | null>(null)
  const [deleting, setDeleting] = useState(false)
  const [draftName, setDraftName] = useState('')

  async function load() {
    try {
      setItems(await getFragments(projectId))
      setError('')
    } catch {
      setError('Не удалось загрузить фрагменты')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [projectId, refreshKey])

  function startEdit(f: FragmentListItem) {
    setEditingId(f.id)
    setDraftName(f.name)
  }

  async function commitEdit() {
    const id = editingId
    const name = draftName.trim()
    setEditingId(null)
    if (!id || !name || name.length > 50) return // пустое или длинное имя не сохраняем
    try {
      await renameFragment(projectId, id, name)
      setItems((prev) => prev.map((x) => (x.id === id ? { ...x, name } : x)))
    } catch {
      setError('Не удалось переименовать фрагмент')
    }
  }

  async function confirmDelete() {
    const id = deleteId
    setDeleteId(null)
    if (!id) return
    setDeleting(true)
    try {
      await deleteFragment(projectId, id)
      setItems((prev) => prev.filter((x) => x.id !== id))
      onDeleted?.(id)
    } catch {
      setError('Не удалось удалить фрагмент')
    } finally {
      setDeleting(false)
    }
  }

  const locked = busy || deleting

  return (
    <aside className="fragments">
      <div className="fragments__head">
        <button className="fragments__close" type="button" onClick={onClose} aria-label="Закрыть" title="Закрыть">
          &lt;
        </button>
        <h2 className="fragments__title">Мои фрагменты</h2>
      </div>

      <button
        type="button"
        disabled={locked}
        className={`fragments__draft ${activeId === null ? 'fragments__draft--active' : ''}`}
        onClick={() => onOpen(null)}
      >
        Общий черновик
      </button>

      {error && <p className="fragments__message fragments__message--error">{error}</p>}
      {loading && <p className="fragments__message">Загрузка...</p>}
      {!loading && !error && items.length === 0 && (
        <p className="fragments__message">Пока нет фрагментов. Выделите отрезок и нажмите «Сохранить фрагмент».</p>
      )}

      <ul className="fragments__list">
        {items.map((f) => (
          <li key={f.id} className={`fragments__item ${activeId === f.id ? 'fragments__item--active' : ''}`}>
            <div
              className="fragments__info"
              role={editingId === f.id ? undefined : 'button'}
              tabIndex={!locked && editingId !== f.id ? 0 : undefined}
              aria-disabled={locked || undefined}
              onClick={() => !locked && editingId !== f.id && onOpen(f.id)}
              onKeyDown={(event) => {
                if (!locked && event.target === event.currentTarget && (event.key === 'Enter' || event.key === ' ')) {
                  event.preventDefault()
                  onOpen(f.id)
                }
              }}
            >
              {editingId === f.id ? (
                <input
                  className="fragments__edit"
                  value={draftName}
                  maxLength={50}
                  autoFocus
                  onChange={(e) => setDraftName(e.target.value)}
                  onBlur={commitEdit}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') commitEdit()
                    if (e.key === 'Escape') setEditingId(null)
                  }}
                  onClick={(e) => e.stopPropagation()}
                />
              ) : (
                <span className="fragments__name" onDoubleClick={() => !deleting && startEdit(f)} title="Двойной клик: переименовать">
                  {f.name}
                </span>
              )}
              <span className="fragments__range">
                {formatTime(f.loop_start)} - {formatTime(f.loop_end)}
              </span>
            </div>
            <button
              className="fragments__delete"
              type="button"
              aria-label="Удалить"
              title="Удалить"
              disabled={locked}
              onClick={() => setDeleteId(f.id)}
            >
              ✕
            </button>
          </li>
        ))}
      </ul>

      {deleteId && (
        <ConfirmModal
          title="Удалить фрагмент?"
          onConfirm={confirmDelete}
          onCancel={() => setDeleteId(null)}
        />
      )}
    </aside>
  )
}
