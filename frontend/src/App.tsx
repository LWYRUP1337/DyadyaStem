import { BrowserRouter, Routes, Route } from 'react-router-dom'
import AuthPage from './pages/Auth/AuthPage'
import DashboardPage from './pages/Dashboard/DashboardPage'
import WorkspacePage from './pages/Workspace/WorkspacePage'
import { RequireAuth, GuestOnly } from './components/common/RequireAuth'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route element={<GuestOnly />}>
          <Route path="/login" element={<AuthPage />} />
        </Route>

        <Route element={<RequireAuth />}>
          <Route path="/" element={<DashboardPage />} />
          <Route path="/projects/:id" element={<WorkspacePage />} />
        </Route>
      </Routes>
    </BrowserRouter>
  )
}
