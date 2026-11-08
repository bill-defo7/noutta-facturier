# NOUTTA Facturier — interface (frontend)

Interface React de la caisse et du back-office, fidèle aux maquettes validées.

| | |
| --- | --- |
| Base | React 19, TypeScript, Vite |
| Routage | React Router 7 |
| Données serveur | TanStack Query (cache, rechargement après chaque action) |
| Style | CSS maison (`src/styles/app.css`), police Inter **embarquée** : aucun accès internet nécessaire |
| Dépendances | 4 au total, aucune bibliothèque de composants |

## Démarrer

```bash
npm install
npm run dev          # http://localhost:5173 (le backend doit tourner sur 8080)
```

Vite transmet `/api` au backend : pas de configuration CORS à faire.

```bash
npm run build        # vérifie les types puis produit dist/
npm run lint         # oxlint
```

## Mise en production (un seul fichier)

```bash
cd frontend && npm run build
cd ../backend && ./mvnw -Pavec-frontend package
# → backend/target/noutta-facturier.jar contient l'API ET l'interface
```

## Écrans

| Route | Écran | Accès |
| --- | --- | --- |
| `/vente` | Caisse : catalogue, calcul d'impression, panier, paiement, impression du reçu/facture | tous |
| `/documents` | Factures, reçus, pro forma, avoirs : filtres, impayés, export Excel | tous |
| `/documents/:id` | Aperçu PDF, paiements, avoir, conversion pro forma, duplication | tous (avoir : gérant) |
| `/stock` | Catalogue, entrées, inventaire, import/export Excel | lecture : tous ; écriture : gérant |
| `/clients` | Fiches clients (NIU, acompte IR) | tous (archivage : gérant) |
| `/rapports` | Chiffre d'affaires, ventes par jour, articles, modes de paiement, vendeurs | gérant |
| `/parametres` | Entreprise, logo, taxes, numérotation, tarifs d'impression, utilisateurs, sauvegarde | gérant |

## Organisation

```
src/
├── main.tsx            point d'entrée (Query, session, notifications, routeur)
├── routes.tsx          routes et gardes d'accès
├── auth/               session (jeton), gardes connexion / gérant
├── lib/                client API, types, formats FCFA et dates, calculs, requêtes
├── components/         interface commune (boutons, fenêtres, tableaux, menu)
├── pages/              un fichier par écran
└── styles/app.css      système visuel (couleurs, composants)
```

## Choix techniques

- **Le serveur fait foi** : les totaux affichés au comptoir sont un aperçu calculé avec les mêmes règles ;
  le backend recalcule tout et attribue le numéro à la validation.
- **Session** : jeton stocké sur le poste, déconnexion automatique à expiration ou si le compte est désactivé.
  Le mot de passe initial doit être changé à la première connexion.
- **Impression** : le reçu ou la facture s'ouvre automatiquement en PDF après la vente
  (fenêtre ouverte au clic pour ne pas être bloquée par le navigateur).
- **Ventes en attente** : un client qui revient plus tard ; conservées sur le poste.
- **Raccourcis** au comptoir : `/` pour chercher un article, `F9` pour encaisser.
- **Accessibilité** : vrais boutons et champs étiquetés, navigation au clavier, fenêtres `<dialog>` natives.
- **Mobile** : le menu se replie, les tableaux défilent horizontalement.
