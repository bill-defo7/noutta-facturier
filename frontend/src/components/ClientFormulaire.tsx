import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { api, messageErreur } from '../lib/api'
import type { Client } from '../lib/types'
import { Bouton, Champ, Fenetre } from './ui'
import { useToast } from './toasts'

interface Props {
  ouverte: boolean
  client?: Client | null
  nomInitial?: string
  onFermer: () => void
  onEnregistre?: (c: Client) => void
}

const vide = { nom: '', adresse: '', niu: '', telephone: '', email: '', retientAcompteIr: false }

/** Création / modification d'une fiche client (utilisé au comptoir et dans l'écran Clients). */
export function ClientFormulaire({ ouverte, client, nomInitial, onFermer, onEnregistre }: Props) {
  const qc = useQueryClient()
  const toast = useToast()
  const [f, setF] = useState(vide)
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    if (!ouverte) return
    setErreur(null)
    setF(
      client
        ? {
            nom: client.nom,
            adresse: client.adresse ?? '',
            niu: client.niu ?? '',
            telephone: client.telephone ?? '',
            email: client.email ?? '',
            retientAcompteIr: client.retientAcompteIr,
          }
        : { ...vide, nom: nomInitial ?? '' },
    )
  }, [ouverte, client, nomInitial])

  async function soumettre(e: FormEvent) {
    e.preventDefault()
    setEnCours(true)
    setErreur(null)
    try {
      const corps = { ...f, actif: client ? client.actif : true }
      const c = client ? await api.put<Client>(`/clients/${client.id}`, corps) : await api.post<Client>('/clients', corps)
      await qc.invalidateQueries({ queryKey: ['clients'] })
      toast.succes(client ? 'Client modifié.' : `Client « ${c.nom} » créé.`)
      onEnregistre?.(c)
      onFermer()
    } catch (err) {
      setErreur(messageErreur(err))
    } finally {
      setEnCours(false)
    }
  }

  const maj = (cle: keyof typeof vide) => (e: ChangeEvent<HTMLInputElement>) =>
    setF((p) => ({ ...p, [cle]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }))

  return (
    <Fenetre
      ouverte={ouverte}
      titre={client ? 'Modifier le client' : 'Nouveau client'}
      onFermer={onFermer}
      pied={
        <>
          <button type="button" className="btn" onClick={onFermer}>Annuler</button>
          <Bouton type="submit" form="form-client" className="btn primary" enCours={enCours} disabled={!f.nom.trim()}>
            Enregistrer
          </Bouton>
        </>
      }
    >
      <form id="form-client" onSubmit={soumettre} style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
        {erreur && <div className="alert err" role="alert">{erreur}</div>}
        <Champ label="Nom ou raison sociale">
          <input className="input" value={f.nom} onChange={maj('nom')} autoFocus required maxLength={150} />
        </Champ>
        <Champ label="Adresse" hint="Adresse, BP, ville">
          <input className="input" value={f.adresse} onChange={maj('adresse')} maxLength={250} />
        </Champ>
        <div className="form-grid">
          <Champ label="NIU">
            <input className="input" value={f.niu} onChange={maj('niu')} maxLength={40} />
          </Champ>
          <Champ label="Téléphone">
            <input className="input" type="tel" value={f.telephone} onChange={maj('telephone')} maxLength={40} />
          </Champ>
        </div>
        <Champ label="Email">
          <input className="input" type="email" value={f.email} onChange={maj('email')} maxLength={120} />
        </Champ>
        <label className="check">
          <input type="checkbox" checked={f.retientAcompteIr} onChange={maj('retientAcompteIr')} />
          <span>
            Retient l'acompte IR à la source
            <span className="hint" style={{ display: 'block' }}>Administrations et grandes entreprises : l'acompte est déduit du net à payer.</span>
          </span>
        </label>
      </form>
    </Fenetre>
  )
}
