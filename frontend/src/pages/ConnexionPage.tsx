import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router'
import { useSession } from '../auth/session'
import { messageErreur } from '../lib/api'
import { Champ, Bouton } from '../components/ui'

export function ConnexionPage() {
  const { utilisateur, connecter, raisonDeconnexion } = useSession()
  const navigate = useNavigate()
  const location = useLocation()
  const [login, setLogin] = useState('')
  const [motDePasse, setMotDePasse] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  if (utilisateur) return <Navigate to="/vente" replace />

  async function soumettre(e: FormEvent) {
    e.preventDefault()
    setErreur(null)
    setEnCours(true)
    try {
      const u = await connecter(login, motDePasse)
      const depuis = (location.state as { depuis?: string } | null)?.depuis
      navigate(u.doitChangerMotDePasse ? '/mot-de-passe' : depuis || '/vente', { replace: true })
    } catch (err) {
      setErreur(messageErreur(err))
      setEnCours(false)
    }
  }

  return (
    <div className="login-page">
      <form className="card login-card" onSubmit={soumettre} noValidate>
        <div className="brand" style={{ padding: 0 }}>
          <div className="brand-mark">NS</div>
          <div>
            <h1 className="brand-name">NOUTTA SARL</h1>
            <div className="brand-sub">Facturation et stock</div>
          </div>
        </div>
        <div>
          <h2 style={{ fontSize: 20, fontWeight: 600 }}>Connexion</h2>
          <p className="muted" style={{ marginTop: 4, fontSize: 13 }}>Identifiez-vous pour ouvrir la caisse.</p>
        </div>
        {(erreur || raisonDeconnexion) && (
          <div className={`alert ${erreur ? 'err' : 'info'}`} role="alert">{erreur ?? raisonDeconnexion}</div>
        )}
        <Champ label="Identifiant">
          <input className="input" autoComplete="username" autoFocus value={login} onChange={(e) => setLogin(e.target.value)} required />
        </Champ>
        <Champ label="Mot de passe">
          <input className="input" type="password" autoComplete="current-password" value={motDePasse} onChange={(e) => setMotDePasse(e.target.value)} required />
        </Champ>
        <Bouton type="submit" className="btn primary lg block" enCours={enCours} disabled={!login || !motDePasse}>
          Se connecter
        </Bouton>
      </form>
    </div>
  )
}
