import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { onAuthChange, storedUser } from '../api/client'
import type { User } from '../api/types'

const AuthContext = createContext<User | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(() => storedUser())

  useEffect(() => {
    const off = onAuthChange(setUser)
    // Keep tabs in sync: logging out in one tab logs out the others.
    const onStorage = (e: StorageEvent) => {
      if (e.key === null || e.key.startsWith('vigil.')) setUser(storedUser())
    }
    window.addEventListener('storage', onStorage)
    return () => {
      off()
      window.removeEventListener('storage', onStorage)
    }
  }, [])

  return <AuthContext.Provider value={user}>{children}</AuthContext.Provider>
}

export function useUser(): User | null {
  return useContext(AuthContext)
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const user = useUser()
  const location = useLocation()
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  return <>{children}</>
}
