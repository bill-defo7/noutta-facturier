# NOUTTA Facturier — API (backend)

Facturation, ventes au comptoir, stock, services d'impression et rapports pour la boutique
NOUTTA SARL (Ambam). Fonctionne **sans internet**, sur le réseau local de la boutique.

| | |
| --- | --- |
| Langage | Java 17 |
| Framework | Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, Actuator) |
| Base de données | PostgreSQL 16, schéma versionné avec Flyway |
| Authentification | Jeton JWT (HS256), rôles GERANT / VENDEUR |
| Documents | PDF (OpenPDF), Excel (Apache POI) |
| Déploiement boutique | Service Windows (WinSW), un seul jar contenant aussi l'interface React |

---

## Démarrage rapide (développeur)

```bash
cp .env.example .env            # optionnel : adapter les valeurs
docker compose up -d            # base PostgreSQL sur localhost:5432
./mvnw spring-boot:run          # API sur http://localhost:8080 (profil dev)
```

Au premier démarrage, Flyway crée les tables et charge les données d'exemple ; l'application crée
le compte **gerant** / **Noutta@2026** (à changer à la première connexion).

Tester : ouvrir `api.http` dans VS Code (extension REST Client) ou IntelliJ, et lancer les requêtes.

```bash
./mvnw test                     # tests unitaires (calculs, montants en lettres, numérotation)
./mvnw -Pavec-frontend package  # jar de production avec l'interface (après npm run build dans ../frontend)
```

## Architecture

Organisation **par fonctionnalité** : chaque dossier contient son entité, son dépôt, son service et son contrôleur.

```
cm.noutta.facturier
├── config/        sécurité JWT, CORS, horloge (Africa/Douala), routage React
├── commun/        erreurs (RFC 9457), pagination, montants, montant en lettres
├── auth/          connexion, changement de mot de passe, anti force brute
├── utilisateur/   comptes gérant / vendeurs
├── parametres/    en-tête entreprise, logo, taux TVA / IR, préfixes de numérotation
├── catalogue/     articles, catégories, import Excel
├── stock/         entrées, sorties, inventaires, historique des mouvements
├── impression/    grille de tarifs d'impression et finitions, calcul au comptoir
├── client/        fiches clients (NIU, acompte IR)
├── document/      factures, reçus, pro forma, avoirs, paiements, numérotation, PDF
├── rapport/       indicateurs de ventes (SQL), exports Excel
├── sauvegarde/    pg_dump automatique et à la demande
└── journal/       traçabilité des actions sensibles
```

## Règles métier garanties par le code

- **Calculs identiques à la facture modèle** : HT 116 800 → TVA 19,25 % 22 484 → TTC 139 284 →
  acompte IR 5,5 % 6 424 → net 132 860 (test `CalculateurMontantsTest`). Montants entiers en FCFA,
  arrondi au franc le plus proche.
- **Numérotation sans trou** : `001/NS/2026`, `R-0001/2026`, `PF-001/2026`, `AV-001/2026`. Le compteur est
  incrémenté par une requête atomique dans la transaction de validation : deux postes ne peuvent pas
  obtenir le même numéro, et une validation qui échoue ne consomme pas de numéro. Remise à 001 chaque année.
- **Document validé = définitif** : il n'est plus modifiable ; on le corrige par un **avoir** (gérant),
  qui remet les articles en stock et réduit le reste à payer.
- **Stock exact même avec plusieurs postes** : la sortie de stock est une mise à jour conditionnelle
  (`quantite >= demandé`) ; si deux vendeurs vendent le dernier article en même temps, un seul y parvient.
  Chaque mouvement est historisé avec le stock obtenu. La base refuse tout stock négatif.
- **Vente au comptoir atomique** (`POST /api/ventes`) : création, validation et encaissement en une
  transaction ; en cas d'erreur, rien n'est enregistré.
- **Prix protégés** : le vendeur ne peut ni modifier un prix, ni saisir une ligne hors catalogue.
  Les prix et désignations sont copiés dans chaque ligne : une ancienne facture reste exacte.
- **Taux et client figés** dans le document au moment de la validation.
- **Traçabilité** : validations, avoirs, paiements, changements de prix, de taux et d'utilisateurs
  sont enregistrés dans le journal (`GET /api/journal`, gérant).

## API

Toutes les routes sont sous `/api`, protégées par `Authorization: Bearer <jeton>` sauf la connexion.
Les erreurs ont toujours la forme `{ "status", "title", "detail" }` : le frontend affiche `detail`.

| Domaine | Routes principales |
| --- | --- |
| Auth | `POST /auth/connexion` · `GET /auth/moi` · `POST /auth/mot-de-passe` |
| Utilisateurs (gérant) | `GET/POST /utilisateurs` · `PUT /utilisateurs/{id}` · `POST /utilisateurs/{id}/reinitialiser-mot-de-passe` |
| Paramètres | `GET/PUT /parametres` · `GET /parametres/numerotation` · `GET/PUT/DELETE /parametres/logo` |
| Catalogue | `GET/POST /articles` · `GET/PUT/DELETE /articles/{id}` · `GET /articles/statistiques` · `POST /articles/import` · `GET /articles/modele-import` · `GET /articles/export` · `GET/POST/PUT /categories` |
| Stock (gérant) | `POST /stock/entrees` · `POST /stock/ajustements` · `GET /stock/mouvements` |
| Impression | `GET/POST/PUT/DELETE /impression/tarifs` · `POST /impression/calcul` |
| Clients | `GET/POST /clients` · `GET/PUT/DELETE /clients/{id}` |
| Ventes et documents | `POST /ventes` · `GET/POST /documents` · `GET/PUT/DELETE /documents/{id}` · `POST /documents/{id}/valider` · `POST /documents/{id}/paiements` · `POST /documents/{id}/avoirs` · `POST /documents/{id}/convertir-en-facture` · `POST /documents/{id}/dupliquer` · `GET /documents/{id}/pdf` · `GET /documents/export` |
| Rapports | `GET /rapports/synthese` · `/par-jour` · `/meilleurs-articles` · `/par-mode-paiement` · `/par-vendeur` · `/par-activite` · `/export` (paramètres `du`, `au` au format AAAA-MM-JJ) |
| Sauvegardes (gérant) | `GET /sauvegardes` · `POST /sauvegardes` |
| Santé (public) | `GET /actuator/health` |

Exemples complets dans [`api.http`](api.http).

## Configuration

`src/main/resources/application.yml` (commun), `application-dev.yml`, `application-prod.yml`.
En production, les secrets sont dans `config/application-prod.yml` **à côté du jar** (modèle dans
`deploy/windows/config/`) ou en variables d'environnement :

| Variable | Rôle |
| --- | --- |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | connexion PostgreSQL |
| `JWT_SECRET` | clé de signature des jetons, 32 caractères minimum (obligatoire en prod) |
| `ADMIN_PASSWORD` | mot de passe initial du compte gérant (premier démarrage seulement) |
| `SERVER_PORT` | port HTTP (8080) |

## Déploiement à la boutique

Voir [`deploy/windows/INSTALLATION.md`](deploy/windows/INSTALLATION.md) : PostgreSQL, Java 17,
service Windows avec redémarrage automatique, pare-feu, sauvegardes, mise à jour avec retour arrière.

## Base de données

- Une migration = un fichier `src/main/resources/db/migration/V<n>__description.sql`.
  **Ne jamais modifier une migration déjà appliquée** : en créer une nouvelle.
- Les contraintes `CHECK` protègent les données même en cas de bug applicatif :
  stock ≥ 0, `TTC = HT + TVA`, `net = TTC − IR`, `montant ligne = quantité × prix`,
  document validé ⇒ numéro + date + validateur.

## Dépannage

| Symptôme | Cause probable |
| --- | --- |
| `Could not resolve placeholder 'JWT_SECRET'` | profil prod sans `config/application-prod.yml` ni variable `JWT_SECRET` |
| `Connection refused` au démarrage | PostgreSQL arrêté : `docker compose up -d` (dev) ou service postgresql-x64-16 (prod) |
| Sauvegarde « pg_dump introuvable » | corriger `app.sauvegarde.pg-dump-chemin` |
| Mot de passe gérant perdu | démarrer une fois avec `app.admin.reinitialiser-mot-de-passe: true` (ou `ADMIN_RESET=true`) : le compte `gerant` reprend le mot de passe initial ; remettre ensuite à `false` |
