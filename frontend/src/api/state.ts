import type { WorkspaceState } from '../types'
import { HttpError, request, USE_MOCKS } from './client'

type Changes = Partial<Omit<WorkspaceState, 'active_fragment_id'>>
type Patch = Changes & Pick<WorkspaceState, 'active_fragment_id'>

interface Backup {
  state: WorkspaceState
  pending: Patch | null
}

const initialState: WorkspaceState = {
  active_fragment_id: null,
  master_volume: 1,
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
  let state = initialState
  let pending: Patch | null = null
  let timer: number | undefined
  let saving = false
  let queued: boolean | undefined

  function readBackup(): Backup | null {
    try {
      const saved = localStorage.getItem(key)
      return saved ? JSON.parse(saved) as Backup : null
    } catch {
      return null
    }
  }

  function writeBackup() {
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

  async function flush(keepalive = false): Promise<void> {
    window.clearTimeout(timer)
    if (!pending) return
    if (saving) {
      queued = keepalive || queued === true
      return
    }

    const sent = pending
    saving = true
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
    } catch {
      return
    } finally {
      saving = false
      const next = queued
      queued = undefined
      if (next !== undefined && pending !== sent) void flush(next)
    }
  }

  return {
    load,
    update,
    flush,
    get activeFragmentId() { return state.active_fragment_id },
  }
}
