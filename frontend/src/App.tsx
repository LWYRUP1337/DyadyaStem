import { BrowserRouter, Routes, Route } from 'react-router-dom'
import AuthPage from './pages/Auth/AuthPage'
import DashboardPage from './pages/Dashboard/DashboardPage'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<AuthPage />} />
        <Route path="/" element={<DashboardPage />} />
        <Route path="/projects/:id" element={<h1>Рабочее пространство (делает Фронт 2)</h1>} />
      </Routes>
    </BrowserRouter>
  )
}