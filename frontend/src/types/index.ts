// ---- Пользователь и авторизация ----
export interface User {
  id: string
  email: string
}

export interface AuthResponse {
  access_token: string
  user: User
}

export interface ApiError {
  detail: string
}

// ---- Проекты ----
export type ProjectStatus = 'processing' | 'ready' | 'error'
export type ProjectModel = 'htdemucs' | 'htdemucs_6s'
export type StemType = 'vocals' | 'drums' | 'bass' | 'other' | 'guitar' | 'piano'

export interface ProjectListItem {
  id: string
  name: string
  status: ProjectStatus
  model?: ProjectModel // бэкенд пока не отдаёт в списке
  //model: ProjectModel // ждём согласования с бэкендом, см. вопрос про model
  duration_sec: number | null
  error_message: string | null
  created_at: string
}

export interface Track {
  id: string
  stem_type: StemType
  url: string // presigned, живёт 1 час
}

export interface ProjectDetail {
  id: string
  name: string
  song_title: string | null
  status: ProjectStatus
  model: ProjectModel
  duration_sec: number | null
  tracks: Track[]
}

// ---- Состояние workspace ----
export interface StemVolume {
  volume: number
  muted: boolean
  solo: boolean
}
export type StemVolumes = Partial<Record<StemType, StemVolume>>

export interface SpeedRampConfig {
  repeats_to_speedup: number // 1–10
  step_percent: number // 2–25
  max_percent: number // 100–150
}

export interface WorkspaceState {
  active_fragment_id: string | null
  master_volume: number
  tempo_ratio: number
  stem_volumes: StemVolumes | null
  loop_start: number | null
  loop_end: number | null
  speed_ramp_config: SpeedRampConfig | null
}

// ---- Фрагменты ----
export interface FragmentListItem {
  id: string
  name: string
  loop_start: number
  loop_end: number
  tempo_ratio: number
  last_practiced_at: string
}

export interface Fragment extends FragmentListItem {
  master_volume: number
  best_tempo_ratio: number
  practice_count: number
  stem_volumes: StemVolumes | null
  speed_ramp_config: SpeedRampConfig | null
  created_at: string
}