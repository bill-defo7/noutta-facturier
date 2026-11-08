import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { api, sessionStockage, surExpiration } from '../lib/api'
import type { Connexion, Utilisateur } from '../lib/types'

interface Session {
  utilisateur: Utilisateur | null
  estGerant: boolean
  connecter: (login: string, motDePasse: string) => Promise<Utilisateur>
  deconnecter: (raison?: string) => void
  majUtilisateur: (u: Utilisateur) => void
  raisonDeconnexion: string | null
}

const Contexte = createContext<Session | null>(null)

function sessionValide(): Connexion | null {
  const s = sessionStockage.lire<Connexion>()
  return s && new Date(s.expireLe).getTime() > Date.now() ? s : null
}

export function SessionProvider({ children }: { children: ReactNode }) {
  const client = useQueryClient()
  const [session, setSession] = useState<Connexion | null>(sessionValide)
  const [raisonDeconnexion, setRaison] = useState<string | null>(null)

  const deconnecter = useCallback(
    (raison?: string) => {
      sessionStockage.effacer()
      setSession(null)
      setRaison(raison ?? null)
      client.clear()
    },
    [client],
  )

  useEffect(() => {
    surExpiration(() => deconnecter('Votre session a expiré. Reconnectez-vous.'))
  }, [deconnecter])

  // Déconnexion automatique à l'heure d'expiration du jeton
  useEffect(() => {
    if (!session) return
    const reste = new Date(session.expireLe).getTime() - Date.now()
    const t = window.setTimeout(() => deconnecter('Votre session a expiré. Reconnectez-vous.'), Math.max(0, reste))
    return () => window.clearTimeout(t)
  }, [session, deconnecter])

  const connecter = useCallback(async (login: string, motDePasse: string) => {
    const c = await api.post<Connexion>('/auth/connexion', { login, motDePasse })
    sessionStockage.ecrire(c)
    setSession(c)
    setRaison(null)
    return c.utilisateur
  }, [])

  const majUtilisateur = useCallback((u: Utilisateur) => {
    setSession((s) => {
      if (!s) return s
      const suivante = { ...s, utilisateur: u }
      sessionStockage.ecrire(suivante)
      return suivante
    })
  }, [])

  const valeur = useMemo<Session>(
    () => ({
      utilisateur: session?.utilisateur ?? null,
      estGerant: session?.utilisateur.role === 'GERANT',
      connecter,
      deconnecter,
      majUtilisateur,
      raisonDeconnexion,
    }),
    [session, connecter, deconnecter, majUtilisateur, raisonDeconnexion],
  )

  return <Contexte.Provider value={valeur}>{children}</Contexte.Provider>
}

export function useSession(): Session {
  const s = useContext(Contexte)
  if (!s) throw new Error('useSession doit être utilisé dans SessionProvider')
  return s
}
