import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { getMe, logout } from '../../api/auth'
import { clearToken } from '../../api/client'
import './Header.css'
import badge from '../../assets/pick-mini-icon.svg'


export default function Header() {
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [open, setOpen] = useState(false)

  useEffect(() => {
    getMe()
      .then((u) => setEmail(u.email))
      .catch(() => {})
  }, [])

  async function handleLogout() {
    try {
      await logout()
    } catch {
      /* токен всё равно удаляем на клиенте, серверного blacklist в MVP нет */
    }
    clearToken()
    navigate('/login', { replace: true })
  }

  return (
    <header className="header">
      <div className="header__user">
        <button className="header__email" onClick={() => setOpen(!open)}>
          {email}
          <img className="header__badge" src={badge} alt="" />
        </button>
        {open && (
          <button className="header__logout" onClick={handleLogout}>
            Выйти
          </button>
        )}
      </div>
    </header>
  )
}