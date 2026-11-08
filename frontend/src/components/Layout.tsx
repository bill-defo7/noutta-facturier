import { useEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { useSession } from '../auth/session'
import { useParametres } from '../lib/queries'
import { initiales } from '../lib/format'
import { Icone, type NomIcone } from './Icone'

interface Entree {
  vers: string
  libelle: string
  icone: NomIcone
  gerant?: boolean
}

const NAVIGATION: Entree[] = [
  { vers: '/vente', libelle: 'Vente', icone: 'vente' },
  { vers: '/documents', libelle: 'Factures et reçus', icone: 'factures' },
  { vers: '/stock', libelle: 'Articles et stock', icone: 'stock' },
  { vers: '/clients', libelle: 'Clients', icone: 'clients' },
  { vers: '/rapports', libelle: 'Rapports', icone: 'rapports', gerant: true },
  { vers: '/parametres', libelle: 'Paramètres', icone: 'parametres', gerant: true },
]

export function Layout() {
  const { utilisateur, estGerant, deconnecter } = useSession()
  const { data: parametres } = useParametres()
  const [menuOuvert, setMenuOuvert] = useState(false)
  const [navOuverte, setNavOuverte] = useState(false)
  const location = useLocation()
  const navigate = useNavigate()
  const menuRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    setNavOuverte(false)
    setMenuOuvert(false)
  }, [location.pathname])

  useEffect(() => {
    if (!menuOuvert) return
    const fermer = (e: MouseEvent) => {
      if (!menuRef.current?.contains(e.target as Node)) setMenuOuvert(false)
    }
    document.addEventListener('mousedown', fermer)
    return () => document.removeEventListener('mousedown', fermer)
  }, [menuOuvert])

  const raison = parametres?.raisonSociale ?? 'NOUTTA SARL'

  return (
    <div className="app">
      <div className="mobile-bar">
        <button type="button" className="icon-btn" aria-label="Ouvrir le menu" onClick={() => setNavOuverte(true)}>
          <Icone nom="menu" />
        </button>
        <span className="brand-name">{raison}</span>
      </div>
      {navOuverte && <div className="scrim" onClick={() => setNavOuverte(false)} />}

      <aside className={`sidebar${navOuverte ? ' open' : ''}`}>
        <div className="brand">
          <div className="brand-mark">
            {parametres?.logoPresent ? <img src="/api/parametres/logo" alt="" /> : initiales(raison)}
          </div>
          <div>
            <div className="brand-name">{raison}</div>
            <div className="brand-sub">Facturation et stock</div>
          </div>
        </div>

        <nav className="nav" aria-label="Navigation principale">
          {NAVIGATION.filter((e) => !e.gerant || estGerant).map((e) => (
            <NavLink key={e.vers} to={e.vers}>
              <Icone nom={e.icone} />
              {e.libelle}
            </NavLink>
          ))}
        </nav>

        <div className="user-box" ref={menuRef}>
          {menuOuvert && (
            <div className="menu" role="menu">
              <button type="button" role="menuitem" onClick={() => navigate('/mot-de-passe')}>
                Changer mon mot de passe
              </button>
              <button type="button" role="menuitem" onClick={() => deconnecter()}>
                Se déconnecter
              </button>
            </div>
          )}
          <button
            type="button"
            className="user-btn"
            aria-haspopup="menu"
            aria-expanded={menuOuvert}
            onClick={() => setMenuOuvert((o) => !o)}
          >
            <span className="avatar">{initiales(utilisateur?.nom ?? '')}</span>
            <span style={{ minWidth: 0 }}>
              <span className="user-name">{utilisateur?.nom}</span>
              <span className="user-role">{estGerant ? 'Gérant' : 'Vendeur'}</span>
            </span>
          </button>
        </div>
      </aside>

      <main className="main" id="contenu">
        <Outlet />
      </main>
    </div>
  )
}
