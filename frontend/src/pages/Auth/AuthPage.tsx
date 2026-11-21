import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import './AuthPage.css'
import logo from '../../assets/logo.svg'
import drop from '../../assets/pick-background.svg'
import { checkEmail, login, register } from '../../api/auth'
import { setToken, HttpError } from '../../api/client'

type Step = 'email' | 'login' | 'register'

function errorText(err: unknown): string {
  if (err instanceof HttpError) {
    if (err.status === 401) return 'Неверный пароль'
    if (err.status === 409) return 'Эта почта уже занята'
    if (err.status === 422) return err.detail
  }
  return 'Что-то пошло не так, попробуйте ещё раз'
}

export default function AuthPage() {
  const navigate = useNavigate()
  const [step, setStep] = useState<Step>('email')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      if (step === 'email') {
        const { exists } = await checkEmail(email.trim().toLowerCase())
        setStep(exists ? 'login' : 'register')
      } else {
        const cleanEmail = email.trim().toLowerCase()
        if (step === 'register' && password.length < 8) {
          setError('Пароль должен быть не короче 8 символов')
          setLoading(false)
          return
        }
        const res =
          step === 'login'
            ? await login(cleanEmail, password)
            : await register(cleanEmail, password, passwordConfirm)
        setToken(res.access_token)
        navigate('/')
      }
    } catch (err) {
      setError(errorText(err))
    } finally {
      setLoading(false)
    }
  }

  function changeEmail() {
    setStep('email')
    setPassword('')
    setPasswordConfirm('')
    setError('')
  }

  const buttonText = step === 'email' ? 'Продолжить' : step === 'login' ? 'Войти' : 'Зарегистрироваться'

  return (
    <div className="auth">
      <img className="auth__drop" src={drop} alt="" />

      <div className="auth__content">
        <p className="auth__tagline">Играй в своем темпе вместе с</p>
        <img className="auth__logo" src={logo} alt="ДядяStem" />

        <form className="auth__form" onSubmit={handleSubmit}>
          <input
            className="auth__input"
            type="email"
            placeholder="Почта"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            readOnly={step !== 'email'}
            required
          />

          {step !== 'email' && (
            <input
              className="auth__input"
              type="password"
              placeholder="Пароль"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoFocus
              required
            />
          )}

          {step === 'register' && (
            <>
              <input
                className="auth__input"
                type="password"
                placeholder="Повторите пароль"
                value={passwordConfirm}
                onChange={(e) => setPasswordConfirm(e.target.value)}
                required
              />
              <p className="auth__hint">От 8 символов</p>
            </>
          )}

          {error && <p className="auth__error">{error}</p>}

          <button className="auth__button" type="submit" disabled={loading}>
            {loading ? '...' : buttonText}
          </button>

          {step !== 'email' && (
            <button className="auth__link" type="button" onClick={changeEmail}>
              Изменить почту
            </button>
          )}
        </form>
      </div>
    </div>
  )
}