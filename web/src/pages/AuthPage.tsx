import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { ApiError, errorMessage, login, register } from '../api/client'
import { LogoMark } from '../components/Logo'
import { Alert, Button, Field, Input } from '../components/ui'
import { useUser } from '../lib/auth'
import { useDocumentTitle } from '../lib/hooks'

export function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  const isLogin = mode === 'login'
  useDocumentTitle(isLogin ? 'Sign in' : 'Create account')
  const user = useUser()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [busy, setBusy] = useState(false)

  if (user) return <Navigate to={from} replace />

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setFieldErrors({})
    try {
      if (isLogin) await login(email.trim(), password)
      else await register(email.trim(), password, displayName.trim())
      navigate(from, { replace: true })
    } catch (err) {
      setError(errorMessage(err))
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="flex min-h-full flex-col justify-center bg-slate-900 px-4 py-12">
      <div className="mx-auto w-full max-w-sm">
        <div className="flex flex-col items-center text-center">
          <LogoMark className="h-12 w-12" />
          <h1 className="mt-4 text-2xl font-semibold tracking-tight text-white">
            {isLogin ? 'Sign in to Vigil' : 'Create your Vigil account'}
          </h1>
          <p className="mt-1 text-sm text-slate-400">Uptime monitoring and status pages</p>
        </div>

        <form onSubmit={submit} className="mt-8 space-y-4 rounded-lg bg-white p-6 shadow-xl" noValidate>
          {error && <Alert>{error}</Alert>}
          {!isLogin && (
            <Field label="Name" htmlFor="displayName" error={fieldErrors.displayName}>
              <Input
                id="displayName"
                autoComplete="name"
                required
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                invalid={!!fieldErrors.displayName}
              />
            </Field>
          )}
          <Field label="Email" htmlFor="email" error={fieldErrors.email}>
            <Input
              id="email"
              type="email"
              autoComplete="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              invalid={!!fieldErrors.email}
            />
          </Field>
          <Field
            label="Password"
            htmlFor="password"
            error={fieldErrors.password}
            hint={isLogin ? undefined : 'At least 8 characters'}
          >
            <Input
              id="password"
              type="password"
              autoComplete={isLogin ? 'current-password' : 'new-password'}
              required
              minLength={isLogin ? undefined : 8}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              invalid={!!fieldErrors.password}
            />
          </Field>
          <Button type="submit" variant="primary" className="w-full" loading={busy}>
            {isLogin ? 'Sign in' : 'Create account'}
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-slate-400">
          {isLogin ? 'New to Vigil? ' : 'Already have an account? '}
          <Link to={isLogin ? '/register' : '/login'} state={location.state} className="font-medium text-emerald-400 hover:text-emerald-300">
            {isLogin ? 'Create an account' : 'Sign in'}
          </Link>
        </p>
      </div>
    </div>
  )
}
