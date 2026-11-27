import type { Fragment, FragmentListItem } from '../types'
import { request, USE_MOCKS } from './client'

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