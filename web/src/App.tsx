import { BrowserRouter, Route, Routes } from 'react-router'
import { Layout } from './components/Layout'
import { ToastProvider } from './components/Toast'
import { AuthProvider, RequireAuth } from './lib/auth'
import { AuthPage } from './pages/AuthPage'
import { Channels } from './pages/Channels'
import { Dashboard } from './pages/Dashboard'
import { Incidents } from './pages/Incidents'
import { MonitorDetail } from './pages/MonitorDetail'
import { MonitorForm } from './pages/MonitorForm'
import { NotFound } from './pages/NotFound'
import { PublicStatus } from './pages/PublicStatus'
import { StatusPages } from './pages/StatusPages'

export function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<AuthPage mode="login" />} />
            <Route path="/register" element={<AuthPage mode="register" />} />
            <Route path="/status/:slug" element={<PublicStatus />} />
            <Route
              element={
                <RequireAuth>
                  <Layout />
                </RequireAuth>
              }
            >
              <Route index element={<Dashboard />} />
              <Route path="monitors/new" element={<MonitorForm />} />
              <Route path="monitors/:id" element={<MonitorDetail />} />
              <Route path="monitors/:id/edit" element={<MonitorForm />} />
              <Route path="incidents" element={<Incidents />} />
              <Route path="channels" element={<Channels />} />
              <Route path="status-pages" element={<StatusPages />} />
            </Route>
            <Route path="*" element={<NotFound />} />
          </Routes>
        </BrowserRouter>
      </ToastProvider>
    </AuthProvider>
  )
}
