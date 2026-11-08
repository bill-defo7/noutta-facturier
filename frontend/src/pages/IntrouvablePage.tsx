import { Link } from 'react-router'
import { EnTetePage, Vide } from '../components/ui'

export function IntrouvablePage() {
  return (
    <>
      <EnTetePage titre="Page introuvable" />
      <div className="page-body">
        <div className="card">
          <Vide icone="alerte" titre="Cette page n'existe pas.">
            <Link to="/vente">Retour à la vente</Link>
          </Vide>
        </div>
      </div>
    </>
  )
}
