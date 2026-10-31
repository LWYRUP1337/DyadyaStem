import { Navigate, Outlet } from 'react-router-dom'
import { getToken } from '../../api/client'

// Страницы внутри этого роута доступны только с токеном
export function RequireAuth() {
  return getToken() ? <Outlet /> : <Navigate to="/login" replace />
}

// Страница входа: если уже вошла, сразу на главную
export function GuestOnly() {
  return getToken() ? <Navigate to="/" replace /> : <Outlet />
}