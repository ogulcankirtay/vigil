import { ButtonLink } from '../components/ui'
import { useDocumentTitle } from '../lib/hooks'

export function NotFound() {
  useDocumentTitle('Not found')
  return (
    <div className="flex min-h-full flex-col items-center justify-center px-4 py-24 text-center">
      <p className="text-sm font-semibold text-emerald-700">404</p>
      <h1 className="mt-2 text-2xl font-semibold text-slate-900">Page not found</h1>
      <p className="mt-1 text-sm text-slate-500">The page you are looking for does not exist.</p>
      <ButtonLink to="/" variant="primary" className="mt-6">
        Go to monitors
      </ButtonLink>
    </div>
  )
}
