import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import type { ProjectListItem } from '../../types'
import { getProjects, deleteProject, renameProject, retryProject, getProjectStatus } from '../../api/projects'
import ProjectCard from './ProjectCard'
import './ProjectsSection.css'
import ConfirmModal from '../common/ConfirmModal'
import searchIcon from '../../assets/search-icon.svg'
import { exportXlsx } from '../../api/export'
import { createErrorText } from '../../utils/errors'

// Поиск по контракту: регистр не важен, каждое слово запроса есть в названии
function matches(name: string, query: string): boolean {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean)
  const lower = name.toLowerCase()
  return words.every((w) => lower.includes(w))
}

export default function ProjectsSection({ reloadKey }: { reloadKey: number }) {
  const navigate = useNavigate()
  const [projects, setProjects] = useState<ProjectListItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [deleteId, setDeleteId] = useState<string | null>(null)
  const [query, setQuery] = useState('')
  const [toast, setToast] = useState('')

  async function load() {
    try {
      setProjects(await getProjects())
      setError('')
    } catch {
      setError('Не удалось загрузить проекты, попробуйте ещё раз')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [reloadKey])

  // Опрос статуса: пока есть проекты в processing, раз в 1,5 с
  useEffect(() => {
    const processing = projects.filter((p) => p.status === 'processing')
    if (processing.length === 0) return

    const timer = setInterval(async () => {
      for (const p of processing) {
        try {
          const res = await getProjectStatus(p.id)
          if (res.status === 'processing') continue
          setProjects((prev) =>
            prev.map((x) =>
              x.id === p.id ? { ...x, status: res.status, error_message: res.error_message ?? null } : x,
            ),
          )
          if (res.status === 'ready') setToast(`Проект «${p.name}» готов к работе`)
          if (res.status === 'error') setToast(`Проект «${p.name}»: ошибка обработки`)
        } catch {
          /* сеть моргнула, попробуем на следующем тике */
        }
      }
    }, 1500)

    return () => clearInterval(timer)
  }, [projects])

  // Уведомление исчезает само через 5 секунд
  useEffect(() => {
    if (!toast) return
    const t = setTimeout(() => setToast(''), 5000)
    return () => clearTimeout(t)
  }, [toast])

  async function handleRename(id: string, name: string) {
    const updated = await renameProject(id, name)
    setProjects((previous) => previous.map((project) =>
      project.id === updated.id ? { ...project, name: updated.name } : project,
    ))
  }

  const visible = useMemo(
    () => projects.filter((p) => matches(p.name, query)),
    [projects, query],
  )

  async function confirmDelete() {
    const id = deleteId
    setDeleteId(null)
    if (!id) return
    try {
      await deleteProject(id)
      setProjects((prev) => prev.filter((p) => p.id !== id))
    } catch {
      setError('Не удалось удалить проект')
    }
  }

  async function handleRetry(id: string) {
    try {
      await retryProject(id)
      await load()
    } catch {
      setError('Не удалось повторить обработку')
    }
  }

  async function handleExport() {
    try {
      await exportXlsx()
    } catch (e) {
      setError(createErrorText(e))
    }
  }

  return (
    <section className="projects">
      <div className="projects__top">
        <h2 className="projects__title">Мои проекты</h2>
        <div className="projects__search-wrap">
          <input
            className="projects__search"
            placeholder="Найти проект"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
          <span className="projects__search-btn">
            <img src={searchIcon} alt="" width={18} height={18} />
          </span>
        </div>

        <button className="projects__export" type="button" onClick={handleExport}>
          Экспорт
        </button>
      </div>

      {error && <p className="projects__message projects__message--error">{error}</p>}
      {loading && <p className="projects__message">Загрузка...</p>}
      {!loading && !error && projects.length === 0 && (
        <p className="projects__message">Пока нет проектов. Создайте первый выше.</p>
      )}
      {!loading && projects.length > 0 && visible.length === 0 && (
        <p className="projects__message">Ничего не найдено</p>
      )}

      {toast && (
        <div className="projects__toast" onClick={() => setToast('')}>
          {toast}
        </div>
      )}

      <div className="projects__grid">
        {visible.map((p) => (
          <ProjectCard
            key={p.id}
            project={p}
            onRename={(name) => handleRename(p.id, name)}
            onOpen={(id) => navigate(`/projects/${id}`)}
            onDelete={(id) => setDeleteId(id)}
            onRetry={handleRetry}
          />
        ))}
      </div>

      {deleteId && (
        <ConfirmModal
          title="Удалить проект?"
          text="Проект и все его дорожки будут удалены безвозвратно."
          onConfirm={confirmDelete}
          onCancel={() => setDeleteId(null)}
        />
      )}
    </section>
  )
}
