import type { ModePaiement, StatutPaiement, TypeDocument } from './types'

/** 139284 → "139 284" (espace simple, identique aux PDF). */
export function fcfa(montant: number): string {
  const signe = montant < 0 ? '-' : ''
  return signe + Math.abs(Math.round(montant)).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ' ')
}

/** 19.25 → "19,25" */
export function taux(valeur: number): string {
  return String(Number(valeur)).replace('.', ',')
}

const DATE = new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: '2-digit', year: 'numeric' })
const DATE_LONGUE = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
const DATE_HEURE = new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' })

/** "2026-10-21" (date ISO sans heure) → Date locale, sans décalage de fuseau. */
function versDate(iso: string): Date {
  return /^\d{4}-\d{2}-\d{2}$/.test(iso) ? new Date(`${iso}T00:00:00`) : new Date(iso)
}

export const dates = {
  courte: (iso: string | null | undefined) => (iso ? DATE.format(versDate(iso)) : '—'),
  longue: (d: Date = new Date()) => {
    const t = DATE_LONGUE.format(d)
    return t.charAt(0).toUpperCase() + t.slice(1)
  },
  heure: (iso: string | null | undefined) => (iso ? DATE_HEURE.format(versDate(iso)).replace(' ', ' · ') : '—'),
  /** Date locale au format AAAA-MM-JJ pour l'API. */
  iso: (d: Date) => {
    const m = String(d.getMonth() + 1).padStart(2, '0')
    const j = String(d.getDate()).padStart(2, '0')
    return `${d.getFullYear()}-${m}-${j}`
  },
}

export const libelles = {
  type: {
    FACTURE: 'Facture',
    RECU: 'Reçu',
    PROFORMA: 'Pro forma',
    AVOIR: 'Avoir',
  } satisfies Record<TypeDocument, string>,
  mode: {
    ESPECES: 'Espèces',
    MTN_MOMO: 'MTN MoMo',
    ORANGE_MONEY: 'Orange Money',
    CHEQUE: 'Chèque',
    VIREMENT: 'Virement',
  } satisfies Record<ModePaiement, string>,
  paiement: {
    NON_PAYE: 'En attente',
    PARTIEL: 'Partiellement payé',
    PAYE: 'Payé',
    SANS_OBJET: '—',
  } satisfies Record<StatutPaiement, string>,
}

export function initiales(nom: string): string {
  const mots = nom.replace(/[[\]]/g, '').trim().split(/\s+/).filter(Boolean)
  return ((mots[0]?.[0] ?? '') + (mots[1]?.[0] ?? '')).toUpperCase() || '?'
}

export function octets(n: number): string {
  if (n < 1024) return `${n} o`
  if (n < 1024 * 1024) return `${Math.round(n / 1024)} Ko`
  return `${(n / 1024 / 1024).toFixed(1).replace('.', ',')} Mo`
}
