import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AppShell } from '../components/AppShell'
import { CalojoyLogo, LOGO_ANIM_MS } from '../components/CalojoyLogo'
import { Creature } from '../components/Creature'
import { Mascot } from '../components/Mascot'
import { Button, Field } from '../components/UI'
import { useAppStore } from '../store/AppStore'

function errorMessage(error: unknown, fallback: string) {
  return error instanceof Error && error.message ? error.message : fallback
}

/** `admin` is the same screen at /admin5619, signing in by username. */
export function LoginPage({ admin = false }: { admin?: boolean }) {
  const navigate = useNavigate()
  const { signIn } = useAppStore()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [remember, setRemember] = useState(!admin)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [celebrating, setCelebrating] = useState(false)
  // The creature politely shuts its eyes while the password is being typed.
  const [typingPassword, setTypingPassword] = useState(false)
  // The logo draws itself first; the creature sleeps until it is done.
  const [logoDone, setLogoDone] = useState(false)
  useEffect(() => {
    const timer = window.setTimeout(() => setLogoDone(true), LOGO_ANIM_MS)
    return () => window.clearTimeout(timer)
  }, [])

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if ((!admin && !email.includes('@')) || password.length < 6) {
      setError('Enter a valid email and a password of at least 6 characters.')
      return
    }
    setBusy(true)
    setError('')
    try {
      const { onboarded } = await signIn(email, password, remember)
      const next = admin ? '/admin5619' : onboarded ? '/home' : '/plan'
      // Let the creature jump up and smile before leaving the screen.
      if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
        navigate(next, { replace: true })
      } else {
        setCelebrating(true)
        window.setTimeout(() => navigate(next, { replace: true }), 1100)
      }
    } catch (signInError) {
      setError(errorMessage(signInError, 'Could not sign you in. Please try again.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AppShell className="auth-shell prelanding-shell">
      <div className="auth-logo-hero">
        <CalojoyLogo animate size="lg" wordmark className="auth-logo-draw" />
      </div>

      <section className="login-hero">
        <h1>Welcome back</h1>
        <p>Turn energy balance into a game you keep playing.</p>
      </section>

      <form
        className="auth-form"
        onSubmit={submit}
        onFocus={(event) => setTypingPassword(event.target.getAttribute('type') === 'password')}
        onBlur={() => setTypingPassword(false)}
      >
        <Field
          label={admin ? 'Username' : 'Email'}
          required
          type={admin ? 'text' : 'email'}
          autoComplete={admin ? 'username' : 'email'}
          placeholder={admin ? 'admin' : 'you@email.com'}
          value={email}
          onChange={(event) => setEmail(event.target.value)}
        />
        <Field
          label="Password"
          type="password"
          required
          autoComplete="current-password"
          placeholder="At least 6 characters"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
        />
        {!admin && (
          <label className="checkbox-row">
            <input type="checkbox" checked={remember} onChange={(event) => setRemember(event.target.checked)} />
            <span>Keep me signed in</span>
          </label>
        )}
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className={`auth-cta-row ${admin ? '' : 'two-actions'}`}>
          <Button type="submit" variant={admin ? 'primary' : 'secondary'} disabled={busy || celebrating}>
            {celebrating ? 'Welcome back!' : busy ? 'Signing in…' : 'Login'}
          </Button>
          {!admin && (
            <Button type="button" disabled={busy || celebrating} onClick={() => navigate('/register')}>
              Register
            </Button>
          )}
        </div>
      </form>

      <div className={`auth-mascot-dock ${busy ? 'is-busy' : ''}`} aria-hidden="true">
        <div className="auth-mascot-stage">
          <span className="auth-dots"><i /><i /><i /></span>
          {/* Wakes once the logo is drawn, watches the fields, looks away from the
              password, spins its curl while signing in and hops on success. */}
          <Creature
            expression={!logoDone ? 'sleepy' : busy ? 'curious' : 'calm'}
            face={typingPassword && !celebrating ? { open: 0.03 } : undefined}
            look={busy ? { x: 0, y: -1 } : undefined}
            watch={logoDone && !celebrating && !typingPassword}
            spin={busy}
            celebrate={celebrating}
            size={200}
          />
        </div>
      </div>
    </AppShell>
  )
}

export function RegisterPage() {
  const navigate = useNavigate()
  const { register } = useAppStore()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (!email.includes('@')) return setError('Enter a valid email address.')
    if (password.length < 6) return setError('Use at least 6 characters for your password.')
    if (password !== confirm) return setError('The passwords do not match.')
    setBusy(true)
    setError('')
    try {
      await register(email, password)
      navigate('/plan', { replace: true })
    } catch (registerError) {
      setError(errorMessage(registerError, 'Could not create your account. Please try again.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AppShell className="auth-shell register-shell">
      <div className="auth-mascot-hero" aria-hidden="true">
        <Mascot expression="calm" size={96} watch />
      </div>

      <section className="auth-intro">
        <h1>Create Account</h1>
        <p>Email and password to start. We’ll ask for your profile next.</p>
      </section>

      <form className="auth-form" onSubmit={submit}>
        <Field
          label="Email"
          required
          type="email"
          autoComplete="email"
          placeholder="you@email.com"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
        />
        <Field
          label="Password"
          type="password"
          required
          autoComplete="new-password"
          placeholder="At least 6 characters"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
        />
        <Field
          label="Confirm password"
          type="password"
          required
          autoComplete="new-password"
          placeholder="Type your password again"
          value={confirm}
          onChange={(event) => setConfirm(event.target.value)}
        />
        {error && <p className="form-error" role="alert">{error}</p>}
        <Button type="submit" disabled={busy}>
          {busy ? 'Creating your account…' : 'Create Account'}
        </Button>
        <p className="auth-switch">
          Already have an account? <Link to="/login">Log in</Link>
        </p>
      </form>
    </AppShell>
  )
}
