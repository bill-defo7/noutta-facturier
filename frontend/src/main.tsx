import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router'
import '@fontsource-variable/inter'
import './styles/app.css'
import { SessionProvider } from './auth/session'
import { ToastProvider } from './components/toasts'
import { routeur } from './routes'
import { ApiError } from './lib/api'

const client = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      refetchOnWindowFocus: true,
      // Pas de nouvelle tentative sur une erreur métier ou de droits : seulement sur coupure réseau
      retry: (essai, erreur) => essai < 2 && erreur instanceof ApiError && erreur.status === 0,
    },
  },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={client}>
      <ToastProvider>
        <SessionProvider>
          <RouterProvider router={routeur} />
        </SessionProvider>
      </ToastProvider>
    </QueryClientProvider>
  </StrictMode>,
)
