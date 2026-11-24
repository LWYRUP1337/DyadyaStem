import type { AuthResponse, User } from '../types'
import { request, USE_MOCKS, HttpError } from './client'

const wait = (ms = 400) => new Promise((r) => setTimeout(r, ms))

// Мок хранит почту в localStorage, чтобы /auth/me знал, кто вошёл
const MOCK_EMAIL_KEY = 'mock_email'
const mockUser = (email: string) => {
  localStorage.setItem(MOCK_EMAIL_KEY, email)
  return { id: 'mock-id', email }
}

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

export async function getMe(): Promise<User> {
  if (USE_MOCKS) {
    await wait(200)
    return { id: 'mock-id', email: localStorage.getItem(MOCK_EMAIL_KEY) ?? 'user@example.com' }
  }
  return request('/auth/me')
}

export async function logout(): Promise<void> {
  if (USE_MOCKS) return
  await request('/auth/logout', { method: 'POST' })
}