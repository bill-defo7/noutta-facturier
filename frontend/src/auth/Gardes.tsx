import { Navigate, Outlet, useLocation } from 'react-router'
import { useSession } from './session'

/** Pages réservées aux utilisateurs connectés ; impose le changement du mot de passe initial. */
export function RequiertConnexion() {
  const { utilisateur } = useSession()
  const location = useLocation()
  if (!utilisateur) return <Navigate to="/connexion" replace state={{ depuis: location.pathname }} />
  if (utilisateur.doitChangerMotDePasse && location.pathname !== '/mot-de-passe') {
    return <Navigate to="/mot-de-passe" replace />
  }
  return <Outlet />
}

/** Pages réservées au gérant (le serveur vérifie aussi les droits). */
export function RequiertGerant() {
  const { estGerant } = useSession()
  return estGerant ? <Outlet /> : <Navigate to="/vente" replace />
}
