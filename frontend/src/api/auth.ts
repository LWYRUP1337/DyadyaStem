import type { AuthResponse } from '../types'
import { request, USE_MOCKS, HttpError } from './client'

const wait = (ms = 400) => new Promise((r) => setTimeout(r, ms))

// Мок: аккаунт «существует», если почта начинается с "test"
const mockUser = (email: string) => ({ id: 'mock-id', email })

export async function checkEmail(email: string): Promise<{ exists: boolean }> {
  if (USE_MOCKS) {
    await wait()
    return { exists: email.toLowerCase().startsWith('test') }
  }
  return request('/auth/email/check', { method: 'POST', body: JSON.stringify({ email }) })
}

export async function login(email: string, password: string): Promise<AuthResponse> {
  if (USE_MOCKS) {
    await wait()
    if (password !== '12345678') throw new HttpError(401, 'Неверный пароль')
    return { access_token: 'mock-token', user: mockUser(email) }
  }
  return request('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) })
}

export async function register(
  email: string,
  password: string,
  password_confirm: string,
): Promise<AuthResponse> {
  if (USE_MOCKS) {
    await wait()
    if (password !== password_confirm) throw new HttpError(422, 'Пароли не совпадают')
    return { access_token: 'mock-token', user: mockUser(email) }
  }
  return request('/auth/register', {
    method: 'POST',
    body: JSON.stringify({ email, password, password_confirm }),
  })
}