export interface User {
  id: string
  email: string
}

export interface AuthResponse {
  access_token: string
  user: User
}

export type ProjectStatus = 'processing' | 'ready' | 'error'
export type ProjectModel = 'htdemucs' | 'htdemucs_6s'

export interface ProjectListItem {
  id: string
  name: string
  status: ProjectStatus
  duration_sec: number | null
  error_message: string | null
  created_at: string
}

export interface ApiError {
  detail: string
}