import './AuthPage.css'
import logo from '../../assets/logo.svg'
import drop from '../../assets/pick-background.svg'

export default function AuthPage() {
  return (
    <div className="auth">
      <img className="auth__drop" src={drop} alt="" />

      <div className="auth__content">
        <p className="auth__tagline">Играй в своем темпе вместе с</p>
        <img className="auth__logo" src={logo} alt="ДядяStem" />

        <form className="auth__form" onSubmit={(e) => e.preventDefault()}>
          <input className="auth__input" type="email" placeholder="Почта" />
          <input className="auth__input" type="password" placeholder="Пароль" />
          <button className="auth__button" type="submit">Войти</button>
        </form>
      </div>
    </div>
  )
}