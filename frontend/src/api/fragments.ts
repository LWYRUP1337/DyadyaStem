import type { Fragment, FragmentListItem, SpeedRampConfig, StemVolumes } from '../types'
import { request, USE_MOCKS, HttpError } from './client'

const wait = (ms = 250) => new Promise((r) => setTimeout(r, ms))

// Мок в форме контракта. Хранится по проектам, чтобы не мешались друг с другом
const mockFragments: Record<string, Fragment[]> = {}

function seed(projectId: string): Fragment[] {
  if (!mockFragments[projectId]) {
    mockFragments[projectId] = [
      {
        id: `${projectId}-f1`,
        name: 'Новый фрагмент',
        loop_start: 84,
        loop_end: 110,
        tempo_ratio: 0.85,
        last_practiced_at: '2026-10-31T18:30:00Z',
        master_volume: 1,
        best_tempo_ratio: 0.9,
        practice_count: 3,
        stem_volumes: null,
        speed_ramp_config: null,
        created_at: '2026-10-30T12:00:00Z',
      },
      {
        id: `${projectId}-f2`,
        name: 'Новый фрагмент 2',
        loop_start: 30,
        loop_end: 52,
        tempo_ratio: 1,
        last_practiced_at: '2026-10-29T09:00:00Z',
        master_volume: 1,
        best_tempo_ratio: 1,
        practice_count: 1,
        stem_volumes: null,
        speed_ramp_config: null,
        created_at: '2026-10-29T09:00:00Z',
      },
    ]
  }
  return mockFragments[projectId]
}

export async function getFragments(projectId: string): Promise<FragmentListItem[]> {
  if (USE_MOCKS) {
    await wait()
    return [...seed(projectId)].sort((a, b) => b.last_practiced_at.localeCompare(a.last_practiced_at))
  }
  const res = await request<{ fragments: FragmentListItem[] }>(`/projects/${projectId}/fragments`)
  return res.fragments
}

export async function renameFragment(projectId: string, fragmentId: string, name: string): Promise<Fragment> {
  if (USE_MOCKS) {
    await wait()
    const f = seed(projectId).find((x) => x.id === fragmentId)
    if (!f) throw new Error('not found')
    f.name = name
    return { ...f }
  }
  return request(`/projects/${projectId}/fragments/${fragmentId}`, {
    method: 'PATCH',
    body: JSON.stringify({ name }),
  })
}

export async function deleteFragment(projectId: string, fragmentId: string): Promise<void> {
  if (USE_MOCKS) {
    await wait()
    mockFragments[projectId] = seed(projectId).filter((x) => x.id !== fragmentId)
    return
  }
  await request(`/projects/${projectId}/fragments/${fragmentId}`, { method: 'DELETE' })
}

export interface FragmentCreateData {
  name: string
  loop_start: number
  loop_end: number
  master_volume: number
  tempo_ratio: number
  stem_volumes: StemVolumes | null
  speed_ramp_config: SpeedRampConfig | null
}

// Имя по контракту генерирует фронт: «Новый фрагмент», «Новый фрагмент 2», ...
export function nextFragmentName(existing: string[]): string {
  const base = 'Новый фрагмент'
  if (!existing.includes(base)) return base
  let n = 2
  while (existing.includes(`${base} ${n}`)) n++
  return `${base} ${n}`
}

export async function createFragment(projectId: string, data: FragmentCreateData): Promise<Fragment> {
  if (USE_MOCKS) {
    await wait()
    const name = data.name.trim()
    if (!name || name.length > 50) throw new HttpError(422, 'Имя фрагмента: от 1 до 50 символов')
    if (data.loop_end - data.loop_start < 1) throw new HttpError(422, 'Фрагмент должен быть не короче 1 секунды')
    const now = new Date().toISOString()
    const fragment: Fragment = {
      id: `${projectId}-f${Date.now()}`,
      ...data,
      name,
      best_tempo_ratio: data.tempo_ratio,
      practice_count: 1,
      last_practiced_at: now,
      created_at: now,
    }
    seed(projectId).push(fragment)
    return { ...fragment }
  }
  return request(`/projects/${projectId}/fragments`, { method: 'POST', body: JSON.stringify(data) })
}

export async function getFragment(projectId: string, fragmentId: string): Promise<Fragment> {
  if (USE_MOCKS) {
    await wait()
    const f = seed(projectId).find((x) => x.id === fragmentId)
    if (!f) throw new HttpError(404, 'not found')
    return { ...f }
  }
  return request(`/projects/${projectId}/fragments/${fragmentId}`)
}