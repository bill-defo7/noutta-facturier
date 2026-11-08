import { useEffect, useState } from 'react'

/** Valeur retardée : évite une requête serveur à chaque touche tapée. */
export function useDiffere<T>(valeur: T, delai = 250): T {
  const [differee, setDifferee] = useState(valeur)
  useEffect(() => {
    const t = window.setTimeout(() => setDifferee(valeur), delai)
    return () => window.clearTimeout(t)
  }, [valeur, delai])
  return differee
}

/** État conservé dans le navigateur (préférences du poste : ventes en attente, filtres). */
export function useStockageLocal<T>(cle: string, initial: T): [T, (v: T | ((p: T) => T)) => void] {
  const [valeur, setValeur] = useState<T>(() => {
    try {
      const brut = localStorage.getItem(cle)
      return brut ? (JSON.parse(brut) as T) : initial
    } catch {
      return initial
    }
  })
  useEffect(() => {
    try {
      localStorage.setItem(cle, JSON.stringify(valeur))
    } catch {
      /* stockage indisponible : on garde la valeur en mémoire */
    }
  }, [cle, valeur])
  return [valeur, setValeur]
}
