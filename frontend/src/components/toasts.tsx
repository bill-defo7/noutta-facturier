import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react'
import { messageErreur } from '../lib/api'
import { Icone } from './Icone'

interface Toast {
  id: number
  texte: string
  type: 'ok' | 'err'
}

interface Notifications {
  succes: (texte: string) => void
  erreur: (e: unknown) => void
}

const Contexte = createContext<Notifications | null>(null)
let compteur = 0

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([])

  const retirer = useCallback((id: number) => setToasts((t) => t.filter((x) => x.id !== id)), [])

  const ajouter = useCallback(
    (texte: string, type: Toast['type']) => {
      const id = ++compteur
      setToasts((t) => [...t.slice(-3), { id, texte, type }])
      window.setTimeout(() => retirer(id), type === 'err' ? 7000 : 4000)
    },
    [retirer],
  )

  const valeur = useMemo<Notifications>(
    () => ({
      succes: (texte) => ajouter(texte, 'ok'),
      erreur: (e) => ajouter(messageErreur(e), 'err'),
    }),
    [ajouter],
  )

  return (
    <Contexte.Provider value={valeur}>
      {children}
      <div className="toasts" role="status" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast ${t.type === 'err' ? 'err' : ''}`}>
            <Icone nom={t.type === 'err' ? 'alerte' : 'valide'} />
            <span>{t.texte}</span>
            <button type="button" aria-label="Fermer" onClick={() => retirer(t.id)}>
              <Icone nom="fermer" className="ic-sm" />
            </button>
          </div>
        ))}
      </div>
    </Contexte.Provider>
  )
}

export function useToast(): Notifications {
  const c = useContext(Contexte)
  if (!c) throw new Error('useToast doit être utilisé dans ToastProvider')
  return c
}
