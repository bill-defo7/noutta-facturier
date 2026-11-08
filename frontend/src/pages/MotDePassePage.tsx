import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { useSession } from '../auth/session'
import { api, messageErreur } from '../lib/api'
import type { Utilisateur } from '../lib/types'
import { Bouton, Champ, EnTetePage } from '../components/ui'
import { useToast } from '../components/toasts'

export function MotDePassePage() {
  const { utilisateur, majUtilisateur } = useSession()
  const toast = useToast()
  const navigate = useNavigate()
  const [ancien, setAncien] = useState('')
  const [nouveau, setNouveau] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)
  const force = utilisateur?.doitChangerMotDePasse

  const trop = nouveau.length > 0 && nouveau.length < 8
  const different = confirmation.length > 0 && confirmation !== nouveau

  async function soumettre(e: FormEvent) {
    e.preventDefault()
    if (nouveau.length < 8 || nouveau !== confirmation) return
    setEnCours(true)
    setErreur(null)
    try {
      await api.post('/auth/mot-de-passe', { ancienMotDePasse: ancien, nouveauMotDePasse: nouveau })
      majUtilisateur(await api.get<Utilisateur>('/auth/moi'))
      toast.succes('Mot de passe modifié.')
      navigate('/vente', { replace: true })
    } catch (err) {
      setErreur(messageErreur(err))
    } finally {
      setEnCours(false)
    }
  }

  return (
    <>
      <EnTetePage titre="Mot de passe" sousTitre={force ? 'Première connexion : choisissez votre mot de passe personnel.' : 'Modifier votre mot de passe'} />
      <div className="page-body">
        <form className="card card-body" style={{ maxWidth: 460, display: 'flex', flexDirection: 'column', gap: 16 }} onSubmit={soumettre}>
          {force && <div className="alert warn">Par sécurité, le mot de passe initial doit être remplacé avant d'utiliser l'application.</div>}
          {erreur && <div className="alert err" role="alert">{erreur}</div>}
          <Champ label="Mot de passe actuel">
            <input className="input" type="password" autoComplete="current-password" value={ancien} onChange={(e) => setAncien(e.target.value)} required />
          </Champ>
          <Champ label="Nouveau mot de passe" hint="8 caractères minimum" erreur={trop ? '8 caractères minimum' : undefined}>
            <input className="input" type="password" autoComplete="new-password" aria-invalid={trop} value={nouveau} onChange={(e) => setNouveau(e.target.value)} required />
          </Champ>
          <Champ label="Confirmer le nouveau mot de passe" erreur={different ? 'Les deux mots de passe sont différents' : undefined}>
            <input className="input" type="password" autoComplete="new-password" aria-invalid={different} value={confirmation} onChange={(e) => setConfirmation(e.target.value)} required />
          </Champ>
          <Bouton type="submit" className="btn primary" enCours={enCours} disabled={!ancien || nouveau.length < 8 || nouveau !== confirmation}>
            Enregistrer le mot de passe
          </Bouton>
        </form>
      </div>
    </>
  )
}
