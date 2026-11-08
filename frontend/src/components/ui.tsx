// Composants d'interface réutilisables : boutons, champs, fenêtres, états vides, pagination.

import { useEffect, useId, useRef, type ButtonHTMLAttributes, type ReactNode, type Ref } from 'react'
import { Icone, type NomIcone } from './Icone'
import type { EtatStock, StatutPaiement, StatutDocument } from '../lib/types'
import { libelles } from '../lib/format'

// ------------------------------------------------------------- en-tête de page

export function EnTetePage({ titre, sousTitre, avant, actions }: {
  titre: ReactNode
  sousTitre?: ReactNode
  avant?: ReactNode
  actions?: ReactNode
}) {
  return (
    <header className="page-header">
      <div>
        {avant}
        <h1 className="page-title">{titre}</h1>
        {sousTitre && <p className="page-sub">{sousTitre}</p>}
      </div>
      {actions && <div className="page-actions">{actions}</div>}
    </header>
  )
}

// ---------------------------------------------------------------------- champs

export function Champ({ label, hint, erreur, children }: {
  label: ReactNode
  hint?: ReactNode
  erreur?: string
  children: ReactNode
}) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {erreur ? <span className="hint" style={{ color: 'var(--danger)' }}>{erreur}</span> : hint && <span className="hint">{hint}</span>}
    </label>
  )
}

export function Recherche({ valeur, onChange, placeholder, label, autoFocus, inputRef }: {
  valeur: string
  onChange: (v: string) => void
  placeholder: string
  label: string
  autoFocus?: boolean
  inputRef?: Ref<HTMLInputElement>
}) {
  return (
    <label className="input-wrap">
      <span className="sr-only">{label}</span>
      <Icone nom="recherche" />
      <input
        ref={inputRef}
        className="input"
        type="search"
        placeholder={placeholder}
        value={valeur}
        autoFocus={autoFocus}
        onChange={(e) => onChange(e.target.value)}
      />
    </label>
  )
}

export function Segmente<T extends string>({ options, valeur, onChange, label }: {
  options: { valeur: T; libelle: string }[]
  valeur: T
  onChange: (v: T) => void
  label: string
}) {
  return (
    <div className="seg" role="group" aria-label={label}>
      {options.map((o) => (
        <button key={o.valeur} type="button" aria-pressed={valeur === o.valeur} onClick={() => onChange(o.valeur)}>
          {o.libelle}
        </button>
      ))}
    </div>
  )
}

// ------------------------------------------------------------------- pastilles

export function PastilleStock({ etat, quantite }: { etat: EtatStock; quantite?: number }) {
  if (etat === 'RUPTURE') return <span className="pill err">Rupture</span>
  if (etat === 'STOCK_BAS') return <span className="pill warn num">{quantite !== undefined ? `${quantite} · stock bas` : 'Stock bas'}</span>
  return <span className="pill ok num">{quantite !== undefined ? quantite : 'Disponible'}</span>
}

export function PastillePaiement({ statut, statutDoc }: { statut: StatutPaiement; statutDoc?: StatutDocument }) {
  if (statutDoc === 'BROUILLON') return <span className="pill neutral">Brouillon</span>
  const classe = statut === 'PAYE' ? 'ok' : statut === 'PARTIEL' ? 'warn' : statut === 'NON_PAYE' ? 'warn' : 'neutral'
  return <span className={`pill ${classe}`}>{libelles.paiement[statut]}</span>
}

// ------------------------------------------------------------------ fenêtres

/**
 * Fenêtre modale basée sur l'élément natif <dialog> : focus, touche Échap et
 * accessibilité gérés par le navigateur.
 */
export function Fenetre({ ouverte, titre, onFermer, children, pied, large }: {
  ouverte: boolean
  titre: ReactNode
  onFermer: () => void
  children: ReactNode
  pied?: ReactNode
  large?: boolean
}) {
  const ref = useRef<HTMLDialogElement>(null)
  const idTitre = useId()

  useEffect(() => {
    const d = ref.current
    if (!d) return
    if (ouverte && !d.open) d.showModal()
    if (!ouverte && d.open) d.close()
  }, [ouverte])

  return (
    <dialog
      ref={ref}
      className={`modal${large ? ' wide' : ''}`}
      aria-labelledby={idTitre}
      onCancel={(e) => {
        e.preventDefault()
        onFermer()
      }}
    >
      {ouverte && (
        <>
          <div className="modal-head">
            <h2 id={idTitre} className="modal-title">{titre}</h2>
            <button type="button" className="icon-btn" aria-label="Fermer" onClick={onFermer}>
              <Icone nom="fermer" />
            </button>
          </div>
          <div className="modal-body">{children}</div>
          {pied && <div className="modal-foot">{pied}</div>}
        </>
      )}
    </dialog>
  )
}

export function Confirmation({ ouverte, titre, message, libelleOk, danger, enCours, onOk, onAnnuler }: {
  ouverte: boolean
  titre: string
  message: ReactNode
  libelleOk: string
  danger?: boolean
  enCours?: boolean
  onOk: () => void
  onAnnuler: () => void
}) {
  return (
    <Fenetre
      ouverte={ouverte}
      titre={titre}
      onFermer={onAnnuler}
      pied={
        <>
          <button type="button" className="btn" onClick={onAnnuler}>Annuler</button>
          <button type="button" className={`btn ${danger ? 'danger' : 'primary'}`} disabled={enCours} onClick={onOk}>
            {enCours && <span className="spinner" />}
            {libelleOk}
          </button>
        </>
      }
    >
      <div style={{ fontSize: 14, lineHeight: 1.55 }}>{message}</div>
    </Fenetre>
  )
}

// --------------------------------------------------------------- états d'affichage

export function Vide({ icone = 'boite', titre, children }: { icone?: NomIcone; titre: string; children?: ReactNode }) {
  return (
    <div className="empty">
      <Icone nom={icone} />
      <span className="empty-title">{titre}</span>
      {children && <span>{children}</span>}
    </div>
  )
}

export function LignesChargement({ colonnes, lignes = 5 }: { colonnes: number; lignes?: number }) {
  return (
    <>
      {Array.from({ length: lignes }, (_, i) => (
        <tr key={i} aria-hidden="true">
          {Array.from({ length: colonnes }, (_, j) => (
            <td key={j}><div className="skeleton" style={{ width: j === 1 ? '70%' : '50%' }} /></td>
          ))}
        </tr>
      ))}
    </>
  )
}

export function Pagination({ page, totalPages, total, unite, onPage }: {
  page: number
  totalPages: number
  total: number
  unite: string
  onPage: (p: number) => void
}) {
  return (
    <div className="pagination">
      <span className="num">{total} {unite}{total > 1 ? 's' : ''}{totalPages > 1 ? ` · page ${page + 1} sur ${totalPages}` : ''}</span>
      {totalPages > 1 && (
        <div style={{ display: 'flex', gap: 8 }}>
          <button type="button" className="btn sm" disabled={page === 0} onClick={() => onPage(page - 1)}>Précédent</button>
          <button type="button" className="btn sm" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)}>Suivant</button>
        </div>
      )}
    </div>
  )
}

export function Bouton({ enCours, children, className = 'btn', disabled, ...props }: ButtonHTMLAttributes<HTMLButtonElement> & { enCours?: boolean }) {
  return (
    <button type="button" className={className} {...props} disabled={enCours || disabled}>
      {enCours && <span className="spinner" aria-hidden="true" />}
      {children}
    </button>
  )
}
