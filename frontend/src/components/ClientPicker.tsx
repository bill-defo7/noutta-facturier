import { useState } from 'react'
import { useClients } from '../lib/queries'
import { useDiffere } from '../lib/hooks'
import type { Client } from '../lib/types'
import { ClientFormulaire } from './ClientFormulaire'
import { Icone } from './Icone'

/** Choix du client au comptoir : recherche, sélection, ou création à la volée. */
export function ClientPicker({ client, onChange, obligatoire }: {
  client: Client | null
  onChange: (c: Client | null) => void
  obligatoire?: boolean
}) {
  const [texte, setTexte] = useState('')
  const [ouvert, setOuvert] = useState(false)
  const [creation, setCreation] = useState(false)
  const q = useDiffere(texte)
  const { data } = useClients({ q, taille: 8, actif: true })

  if (client) {
    return (
      <div className="selected-box">
        <div style={{ minWidth: 0 }}>
          <div style={{ fontWeight: 600 }}>{client.nom}</div>
          <div className="cell-sub">
            {[client.niu && `NIU ${client.niu}`, client.retientAcompteIr && "retient l'acompte IR"].filter(Boolean).join(' · ') || 'Fiche client'}
          </div>
        </div>
        <button type="button" className="btn sm" onClick={() => onChange(null)}>Changer</button>
      </div>
    )
  }

  return (
    <div className="picker">
      <label className="input-wrap">
        <span className="sr-only">Rechercher un client</span>
        <Icone nom="recherche" />
        <input
          className="input"
          placeholder={obligatoire ? 'Rechercher ou créer le client' : 'Client de passage, ou rechercher'}
          value={texte}
          onChange={(e) => {
            setTexte(e.target.value)
            setOuvert(true)
          }}
          onFocus={() => setOuvert(true)}
          onBlur={() => window.setTimeout(() => setOuvert(false), 150)}
          role="combobox"
          aria-expanded={ouvert}
          aria-autocomplete="list"
        />
      </label>
      {ouvert && (
        <ul className="picker-list" role="listbox">
          {data?.contenu.map((c) => (
            <li key={c.id}>
              <button type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => { onChange(c); setTexte('') }}>
                <div style={{ fontWeight: 500 }}>{c.nom}</div>
                {(c.niu || c.telephone) && <div className="cell-sub">{[c.niu, c.telephone].filter(Boolean).join(' · ')}</div>}
              </button>
            </li>
          ))}
          <li>
            <button type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => setCreation(true)} style={{ color: 'var(--accent)', fontWeight: 500 }}>
              + Nouveau client{texte.trim() ? ` « ${texte.trim()} »` : ''}
            </button>
          </li>
        </ul>
      )}
      <ClientFormulaire
        ouverte={creation}
        nomInitial={texte.trim()}
        onFermer={() => setCreation(false)}
        onEnregistre={(c) => {
          onChange(c)
          setTexte('')
        }}
      />
    </div>
  )
}
