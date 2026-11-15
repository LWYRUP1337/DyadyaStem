import type { ProjectDetail, ProjectListItem, ProjectModel, StemType } from '../types'
import { request, USE_MOCKS } from './client'

const wait = (ms = 300) => new Promise((r) => setTimeout(r, ms))

let mockProjects: ProjectListItem[] = [
  { id: '1', name: 'Название проекта', status: 'ready', model: 'htdemucs', duration_sec: 193, error_message: null, created_at: '2026-10-31T18:30:00Z' },
  { id: '2', name: 'Другой проект', status: 'ready', model: 'htdemucs_6s', duration_sec: 245, error_message: null, created_at: '2026-10-30T12:00:00Z' },
  { id: '3', name: 'Проект в обработке', status: 'processing', model: 'htdemucs', duration_sec: null, error_message: null, created_at: '2026-10-31T20:00:00Z' },
  { id: '4', name: 'Проект с ошибкой', status: 'error', model: 'htdemucs', duration_sec: null, error_message: 'Трек длиннее 10 минут', created_at: '2026-10-29T09:00:00Z' },
]

export async function getProjects(): Promise<ProjectListItem[]> {
  if (USE_MOCKS) {
    await wait()
    return [...mockProjects]
  }
  const res = await request<{ projects: ProjectListItem[] }>('/projects')
  return res.projects
}

export async function getProject(id: string): Promise<ProjectDetail> {
  if (USE_MOCKS) {
    await wait()
    const p = mockProjects.find((x) => x.id === id)
    if (!p) throw new Error('not found')
    const stems: StemType[] =
      p.model === 'htdemucs_6s'
        ? ['vocals', 'drums', 'bass', 'other', 'guitar', 'piano']
        : ['vocals', 'drums', 'bass', 'other']
    return {
      id: p.id,
      name: p.name,
      song_title: null,
      status: p.status,
      model: p.model,
      duration_sec: p.duration_sec,
      // тестовые стемы кладёт Фронт 2 в frontend/public/mock-stems/ (mp3 в git не коммитим)
      tracks:
        p.status === 'ready'
          ? stems.map((s) => ({ id: `${p.id}-${s}`, stem_type: s, url: `/mock-stems/${s}.mp3` }))
          : [],
    }
  }
  return request(`/projects/${id}`)
}

export async function deleteProject(id: string): Promise<void> {
  if (USE_MOCKS) {
    await wait()
    mockProjects = mockProjects.filter((p) => p.id !== id)
    return
  }
  await request(`/projects/${id}`, { method: 'DELETE' })
}

export async function retryProject(id: string): Promise<void> {
  if (USE_MOCKS) {
    await wait()
    mockProjects = mockProjects.map((p) =>
      p.id === id ? { ...p, status: 'processing', error_message: null } : p,
    )
    return
  }
  await request(`/projects/${id}/retry`, { method: 'POST' })
}

export async function createProject(
  file: File,
  name: string,
  model: ProjectModel,
): Promise<{ id: string; status: 'processing' }> {
  if (USE_MOCKS) {
    await wait(600)
    const id = String(Date.now())
    mockProjects = [
      { id, name, status: 'processing', model, duration_sec: null, error_message: null, created_at: new Date().toISOString() },
      ...mockProjects,
    ]
    return { id, status: 'processing' }
  }
  const form = new FormData()
  form.append('name', name)
  form.append('model', model)
  form.append('file', file)
  return request('/projects', { method: 'POST', body: form })
}