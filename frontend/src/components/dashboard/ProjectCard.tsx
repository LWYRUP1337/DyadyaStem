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
  onOpen: (id: string) => void
  onDelete: (id: string) => void
  onRetry: (id: string) => void
}

export default function ProjectCard({ project, onOpen, onDelete, onRetry }: Props) {
  const { status } = project
  const nameCharacters = Array.from(project.name)
  const isNameTruncated = nameCharacters.length > 13
  const displayName = isNameTruncated ? nameCharacters.slice(0, 10).join('') + '...' : project.name

  return (
    <article className="card">
      <div
        className={`card__body ${status === 'ready' ? 'card__body--clickable' : ''}`}
        onClick={() => status === 'ready' && onOpen(project.id)}
      >
        <div className="card__heading tooltip-anchor">
          <h3
            className="card__name"
            tabIndex={isNameTruncated ? 0 : undefined}
            aria-label={isNameTruncated ? project.name : undefined}
          >
            {displayName}
          </h3>
          {isNameTruncated && (
            <span className="app-tooltip" aria-hidden="true">{project.name}</span>
          )}
        </div>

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