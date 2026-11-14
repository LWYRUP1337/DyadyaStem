import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import type { ProjectListItem } from '../../types'
import { getProjects, deleteProject, retryProject } from '../../api/projects'
import ProjectCard from './ProjectCard'
import './ProjectsSection.css'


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
  const [query, setQuery] = useState('')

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

  
  const visible = useMemo(
    () => projects.filter((p) => matches(p.name, query)),
    [projects, query],
  )

  async function handleDelete(id: string) {
    // временное подтверждение, потом заменим на модалку в стиле макета
    if (!window.confirm('Удалить проект?')) return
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

  return (
    <section className="projects">
      <div className="projects__top">
        <h2 className="projects__title">Мои проекты</h2>
        <input
          className="projects__search"
          placeholder="Найти проект"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
      </div>

      {error && <p className="projects__message projects__message--error">{error}</p>}
      {loading && <p className="projects__message">Загрузка...</p>}
      {!loading && !error && projects.length === 0 && (
        <p className="projects__message">Пока нет проектов. Создайте первый выше.</p>
      )}
      {!loading && projects.length > 0 && visible.length === 0 && (
        <p className="projects__message">Ничего не найдено</p>
      )}

      <div className="projects__grid">
        {visible.map((p) => (
          <ProjectCard
            key={p.id}
            project={p}
            onOpen={(id) => navigate(`/projects/${id}`)}
            onDelete={handleDelete}
            onRetry={handleRetry}
          />
        ))}
      </div>
    </section>
  )
}