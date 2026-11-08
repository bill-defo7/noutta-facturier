import { createBrowserRouter, Navigate } from 'react-router'
import { RequiertConnexion, RequiertGerant } from './auth/Gardes'
import { Layout } from './components/Layout'
import { ConnexionPage } from './pages/ConnexionPage'
import { MotDePassePage } from './pages/MotDePassePage'
import { VentePage } from './pages/VentePage'
import { DocumentsPage } from './pages/DocumentsPage'
import { DocumentPage } from './pages/DocumentPage'
import { StockPage } from './pages/StockPage'
import { ClientsPage } from './pages/ClientsPage'
import { RapportsPage } from './pages/RapportsPage'
import { ParametresPage } from './pages/ParametresPage'
import { IntrouvablePage } from './pages/IntrouvablePage'

export const routeur = createBrowserRouter([
  { path: '/connexion', element: <ConnexionPage /> },
  {
    element: <RequiertConnexion />,
    children: [
      {
        element: <Layout />,
        children: [
          { index: true, element: <Navigate to="/vente" replace /> },
          { path: '/vente', element: <VentePage /> },
          { path: '/documents', element: <DocumentsPage /> },
          { path: '/documents/:id', element: <DocumentPage /> },
          { path: '/stock', element: <StockPage /> },
          { path: '/clients', element: <ClientsPage /> },
          { path: '/mot-de-passe', element: <MotDePassePage /> },
          {
            element: <RequiertGerant />,
            children: [
              { path: '/rapports', element: <RapportsPage /> },
              { path: '/parametres', element: <ParametresPage /> },
            ],
          },
          { path: '*', element: <IntrouvablePage /> },
        ],
      },
    ],
  },
])
