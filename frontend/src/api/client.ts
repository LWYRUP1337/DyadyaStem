const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8000'
export const USE_MOCKS = import.meta.env.VITE_USE_MOCKS === 'true'

const TOKEN_KEY = 'access_token'
export const getToken = () => localStorage.getItem(TOKEN_KEY)
export const setToken = (token: string) => localStorage.setItem(TOKEN_KEY, token)
export const clearToken = () => localStorage.removeItem(TOKEN_KEY)

export class HttpError extends Error {
  status: number
  detail: string
  constructor(status: number, detail: string) {
    super(detail)
    this.status = status
    this.detail = detail
  }
}

export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (options.body && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json')
  }

  const res = await fetch(`${API_URL}${path}`, { ...options, headers })

  // 401 при уже сохранённом токене = токен протух, возвращаем на вход.
  // Без токена (неверный пароль при входе) это обычная ошибка формы.
  if (res.status === 401 && token) {
    clearToken()
    window.location.href = '/login'
  }

  if (!res.ok) {
    let detail = 'Что-то пошло не так, попробуйте ещё раз'
    try {
      detail = (await res.json()).detail ?? detail
    } catch {
      /* тело не JSON, оставляем общий текст */
    }
    throw new HttpError(res.status, detail)
  }

  return res.status === 204 ? (undefined as T) : ((await res.json()) as T)
}