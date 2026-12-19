import type { WorkspaceState } from '../types'
import { HttpError, request, USE_MOCKS } from './client'
import { getFragment } from './fragments'

type Changes = Partial<Omit<WorkspaceState, 'active_fragment_id'>>
type Patch = Changes & Pick<WorkspaceState, 'active_fragment_id'>

interface Backup {
  state: WorkspaceState
  pending: Patch | null
}

export const DEFAULT_MASTER_VOLUME = 0.6

const initialState: WorkspaceState = {
  active_fragment_id: null,
  master_volume: DEFAULT_MASTER_VOLUME,
  tempo_ratio: 1,
  stem_volumes: null,
  loop_start: null,
  loop_end: null,
  speed_ramp_config: null,
}

const SAVE_DELAY = 1500

export function workspaceState(projectId: string) {
  const path = `/projects/${projectId}/state`
  const key = `workspace:${USE_MOCKS ? 'mock' : 'api'}:${projectId}`
  const mockStates = new Map<string | null, WorkspaceState>()
  let state = initialState
  let pending: Patch | null = null
  let timer: number | undefined
  let saving: Promise<boolean> | null = null

  function readBackup(): Backup | null {
    try {
      const saved = localStorage.getItem(key)
      const backup = saved ? JSON.parse(saved) as Backup : null
      if (USE_MOCKS && backup?.state.active_fragment_id) {
        const draft = localStorage.getItem(`${key}:draft`)
        return draft ? { state: JSON.parse(draft) as WorkspaceState, pending: null } : null
      }
      return backup
    } catch {
      return null
    }
  }

  function writeBackup() {
    if (USE_MOCKS && state.active_fragment_id !== null) return
    try {
      localStorage.setItem(key, JSON.stringify({ state, pending }))
    } catch {
      return
    }
  }

  function schedule() {
    window.clearTimeout(timer)
    timer = window.setTimeout(() => void flush(), SAVE_DELAY)
  }

  async function load(): Promise<WorkspaceState> {
    const backup = readBackup()
    if (USE_MOCKS) {
      state = backup?.state ?? initialState
      return state
    }

    try {
      state = await request<WorkspaceState>(path)
    } catch (error) {
      if (!backup || (error instanceof HttpError && error.status < 500)) throw error
      state = backup.state
    }

    if (backup?.pending && backup.pending.active_fragment_id === state.active_fragment_id) {
      pending = backup.pending
      state = { ...state, ...pending }
    }
    writeBackup()
    return state
  }

  function update(changes: Changes) {
    state = { ...state, ...changes }
    pending = { ...pending, ...changes, active_fragment_id: state.active_fragment_id }
    writeBackup()
    schedule()
  }

  async function flush(keepalive = false): Promise<boolean> {
    window.clearTimeout(timer)
    while (saving) {
      if (!(await saving)) return false
    }
    if (!pending) return true

    const sent = pending
    saving = save(sent, keepalive)
    try {
      return await saving
    } finally {
      saving = null
    }
  }

  async function save(sent: Patch, keepalive: boolean): Promise<boolean> {
    try {
      if (!USE_MOCKS) {
        await request<WorkspaceState>(path, {
          method: 'PATCH',
          body: JSON.stringify(sent),
          keepalive,
        })
      }
      if (pending === sent) {
        pending = null
        writeBackup()
      }
      return true
    } catch {
      return false
    }
  }

  async function activate(fragmentId: string | null, deleted = false): Promise<WorkspaceState> {
    if (deleted) {
      window.clearTimeout(timer)
      pending = null
      await saving
      writeBackup()
    } else if (!(await flush())) {
      throw new Error('Не удалось сохранить текущие настройки')
    }

    if (USE_MOCKS) {
      if (deleted) mockStates.delete(state.active_fragment_id)
      else mockStates.set(state.active_fragment_id, state)

      const saved = mockStates.get(fragmentId)
      if (saved || fragmentId === null) {
        state = saved ?? initialState
      } else {
        const fragment = await getFragment(projectId, fragmentId)
        const { master_volume, tempo_ratio, stem_volumes, loop_start, loop_end, speed_ramp_config } = fragment
        state = { active_fragment_id: fragmentId, master_volume, tempo_ratio, stem_volumes, loop_start, loop_end, speed_ramp_config }
      }
    } else {
      if (fragmentId !== null) await getFragment(projectId, fragmentId)
      state = await request<WorkspaceState>(path, {
        method: 'PATCH',
        body: JSON.stringify({ active_fragment_id: fragmentId }),
      })
    }
    writeBackup()
    return state
  }

  return {
    load,
    update,
    flush,
    activate,
    get activeFragmentId() { return state.active_fragment_id },
  }
}
