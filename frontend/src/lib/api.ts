// Client HTTP unique : ajoute le jeton, traduit les erreurs de l'API en messages lisibles,
// déconnecte proprement quand la session expire.

const BASE = '/api'
const CLE_SESSION = 'noutta.session'

export class ApiError extends Error {
  readonly status: number
  readonly erreurs: Record<string, string> | undefined

  constructor(status: number, message: string, erreurs?: Record<string, string>) {
    super(message)
    this.status = status
    this.erreurs = erreurs
  }
}

type Ecouteur = () => void
let surSessionExpiree: Ecouteur = () => {}

export function surExpiration(fn: Ecouteur) {
  surSessionExpiree = fn
}

export function lireJeton(): string | null {
  try {
    const brut = localStorage.getItem(CLE_SESSION)
    if (!brut) return null
    const s = JSON.parse(brut) as { jeton: string; expireLe: string }
    return new Date(s.expireLe).getTime() > Date.now() ? s.jeton : null
  } catch {
    return null
  }
}

export const sessionStockage = {
  lire<T>(): T | null {
    try {
      const brut = localStorage.getItem(CLE_SESSION)
      return brut ? (JSON.parse(brut) as T) : null
    } catch {
      return null
    }
  },
  ecrire(valeur: unknown) {
    try {
      localStorage.setItem(CLE_SESSION, JSON.stringify(valeur))
    } catch {
      /* stockage indisponible : la session ne survivra pas au rechargement */
    }
  },
  effacer() {
    try {
      localStorage.removeItem(CLE_SESSION)
    } catch {
      /* rien */
    }
  },
}

type Parametres = Record<string, string | number | boolean | null | undefined>

function construireUrl(chemin: string, params?: Parametres) {
  const url = new URL(BASE + chemin, window.location.origin)
  if (params) {
    for (const [cle, valeur] of Object.entries(params)) {
      if (valeur !== undefined && valeur !== null && valeur !== '') url.searchParams.set(cle, String(valeur))
    }
  }
  return url.pathname + url.search
}

async function executer(methode: string, chemin: string, options: { params?: Parametres; corps?: unknown } = {}) {
  const entetes: Record<string, string> = { Accept: 'application/json' }
  const jeton = lireJeton()
  if (jeton) entetes.Authorization = `Bearer ${jeton}`
  let body: BodyInit | undefined
  if (options.corps instanceof FormData) {
    body = options.corps
  } else if (options.corps !== undefined) {
    entetes['Content-Type'] = 'application/json'
    body = JSON.stringify(options.corps)
  }

  let reponse: Response
  try {
    reponse = await fetch(construireUrl(chemin, options.params), { method: methode, headers: entetes, body })
  } catch {
    throw new ApiError(0, 'Serveur injoignable. Vérifiez que le PC serveur est allumé et connecté au réseau.')
  }

  if (reponse.status === 401 && chemin !== '/auth/connexion') {
    surSessionExpiree()
    throw new ApiError(401, 'Votre session a expiré. Reconnectez-vous.')
  }
  if (!reponse.ok) {
    let message = `Erreur ${reponse.status}`
    let erreurs: Record<string, string> | undefined
    try {
      const pb = (await reponse.json()) as { detail?: string; title?: string; erreurs?: Record<string, string> }
      message = pb.detail || pb.title || message
      erreurs = pb.erreurs
    } catch {
      /* réponse sans corps JSON */
    }
    if (reponse.status === 403 && message.startsWith('Erreur')) message = 'Cette action est réservée au gérant.'
    throw new ApiError(reponse.status, message, erreurs)
  }
  return reponse
}

async function json<T>(reponse: Response): Promise<T> {
  if (reponse.status === 204) return undefined as T
  const texte = await reponse.text()
  return (texte ? JSON.parse(texte) : undefined) as T
}

export const api = {
  get: async <T>(chemin: string, params?: Parametres) => json<T>(await executer('GET', chemin, { params })),
  post: async <T>(chemin: string, corps?: unknown) => json<T>(await executer('POST', chemin, { corps })),
  put: async <T>(chemin: string, corps?: unknown) => json<T>(await executer('PUT', chemin, { corps })),
  delete: async (chemin: string) => {
    await executer('DELETE', chemin)
  },
  blob: async (chemin: string, params?: Parametres) => (await executer('GET', chemin, { params })).blob(),
}

/** Ouvre un PDF protégé dans un nouvel onglet (fenêtre ouverte tout de suite pour éviter le bloqueur). */
export async function ouvrirPdf(chemin: string) {
  const fenetre = window.open('', '_blank')
  try {
    const blob = await api.blob(chemin)
    const url = URL.createObjectURL(blob)
    if (fenetre) fenetre.location.href = url
    else window.location.href = url
    setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch (e) {
    fenetre?.close()
    throw e
  }
}

/**
 * Pour afficher un PDF APRÈS une requête (ex. vente puis reçu) : la fenêtre doit être ouverte
 * pendant le clic, sinon le navigateur la bloque. On l'ouvre donc d'abord, puis on la remplit.
 */
export function preparerFenetre(): Window | null {
  const w = window.open('', '_blank')
  if (w) w.document.title = 'Préparation du document…'
  return w
}

export async function afficherPdfDans(fenetre: Window | null, chemin: string) {
  try {
    const url = URL.createObjectURL(await api.blob(chemin))
    if (fenetre && !fenetre.closed) fenetre.location.href = url
    else window.open(url, '_blank')
    setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch (e) {
    fenetre?.close()
    throw e
  }
}

/** Télécharge un fichier protégé (Excel, PDF) sous le nom donné. */
export async function telecharger(chemin: string, nomFichier: string, params?: Parametres) {
  const blob = await api.blob(chemin, params)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = nomFichier
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 10_000)
}

export function messageErreur(e: unknown): string {
  if (e instanceof ApiError) return e.message
  if (e instanceof Error) return e.message
  return 'Une erreur inattendue est survenue.'
}
