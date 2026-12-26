import { useEffect, useState, type ReactNode } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { logout } from '../api/client'
import { useUser } from '../lib/auth'
import { Logo } from './Logo'

function Icon({ d }: { d: string }) {
  return (
    <svg viewBox="0 0 24 24" className="h-5 w-5 shrink-0" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={d} />
    </svg>
  )
}

const nav: { to: string; label: string; icon: string; end?: boolean }[] = [
  { to: '/', label: 'Monitors', icon: 'M3 12h4l3-8 4 16 3-8h4', end: true },
  { to: '/incidents', label: 'Incidents', icon: 'M12 9v4m0 4h.01M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0Z' },
  { to: '/channels', label: 'Notifications', icon: 'M18 8a6 6 0 1 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0' },
  { to: '/status-pages', label: 'Status pages', icon: 'M4 5h16v14H4zM4 9h16M8 13h3m-3 3h6' },
]

function NavItem({ to, label, icon, end }: (typeof nav)[number]) {
  return (
    <NavLink
      to={to}
      end={end}
      className={({ isActive }) =>
        `flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium transition-colors ${
          isActive ? 'bg-slate-800 text-white' : 'text-slate-300 hover:bg-slate-800/60 hover:text-white'
        }`
      }
    >
      <Icon d={icon} />
      {label}
    </NavLink>
  )
}

function Sidebar({ footer }: { footer: ReactNode }) {
  return (
    <div className="flex h-full flex-col bg-slate-900 px-3 py-5">
      <div className="px-2">
        <Logo />
      </div>
      <nav className="mt-8 flex flex-1 flex-col gap-1" aria-label="Main">
        {nav.map((item) => (
          <NavItem key={item.to} {...item} />
        ))}
      </nav>
      {footer}
    </div>
  )
}

export function Layout() {
  const user = useUser()
  const navigate = useNavigate()
  const location = useLocation()
  const [open, setOpen] = useState(false)

  useEffect(() => setOpen(false), [location.pathname])

  const onLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  const footer = (
    <div className="mt-6 border-t border-slate-800 px-2 pt-4">
      <p className="truncate text-sm font-medium text-white">{user?.displayName}</p>
      <p className="truncate text-xs text-slate-400">{user?.email}</p>
      <button
        type="button"
        onClick={onLogout}
        className="mt-3 w-full rounded-md px-3 py-1.5 text-left text-sm text-slate-300 ring-1 ring-slate-700 hover:bg-slate-800 hover:text-white"
      >
        Sign out
      </button>
    </div>
  )

  return (
    <div className="min-h-full">
      {/* desktop sidebar */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-60 lg:block">
        <Sidebar footer={footer} />
      </aside>

      {/* mobile top bar + drawer */}
      <div className="sticky top-0 z-30 flex items-center justify-between bg-slate-900 px-4 py-3 lg:hidden">
        <Logo />
        <button
          type="button"
          onClick={() => setOpen(true)}
          className="rounded-md p-2 text-slate-300 hover:bg-slate-800 hover:text-white"
          aria-label="Open menu"
        >
          <Icon d="M4 6h16M4 12h16M4 18h16" />
        </button>
      </div>
      {open && (
        <div className="fixed inset-0 z-40 lg:hidden" role="dialog" aria-modal="true">
          <div className="absolute inset-0 bg-slate-950/60" onClick={() => setOpen(false)} />
          <div className="absolute inset-y-0 left-0 w-64">
            <Sidebar footer={footer} />
          </div>
        </div>
      )}

      <main className="lg:pl-60">
        <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
          <Outlet />
        </div>
      </main>
    </div>
  )
}
