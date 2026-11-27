# NOUTTA Facturier : version bureau (un seul PC)

L'application s'installe comme un logiciel Windows ordinaire : **un installeur `.exe`, une icône sur le bureau**.
Aucun service ne tourne en permanence et aucun Java ni PostgreSQL n'est à installer séparément.

```
Double-clic sur l'icône
  └─ Lanceur (cm.noutta.facturier.bureau.Lanceur)
       ├─ PostgreSQL embarqué  démarré sur 127.0.0.1 (port libre, à partir de 54329)
       ├─ Spring Boot          profil « bureau », sur 127.0.0.1 (port libre, à partir de 18080)
       └─ Edge --app           fenêtre dédiée, sans barre d'adresse, profil séparé
Fermeture de la fenêtre
  └─ sauvegarde (pg_dump) → arrêt Spring → arrêt PostgreSQL → plus rien ne tourne
```

| Élément | Où |
|---|---|
| Programme (lecture seule) | `C:\Program Files\NOUTTA Facturier\` : Java réduit, application, PostgreSQL dans `app\pgsql` |
| Données | `C:\NOUTTA\donnees\` : base, profil de la fenêtre, cache de démarrage, `secrets.properties` |
| Sauvegardes | `C:\NOUTTA\sauvegardes\` : une par fermeture, conservées 60 jours |
| Journaux | `C:\NOUTTA\logs\` : `lanceur.log`, `noutta-facturier.log`, `postgres.log` |

Le code métier n'a pas changé : mêmes écrans, mêmes calculs, mêmes PDF que la version serveur testée (blocs A à K).
La version serveur (`deploy/windows`) reste disponible pour une boutique à plusieurs postes.

## Points techniques

- **Instance unique** : un 2ᵉ double-clic réaffiche la fenêtre au lieu de tout relancer (verrou + connexion locale).
  Pendant une fermeture, le 2ᵉ lancement attend la fin puis démarre normalement.
- **Fermeture détectée** par le verrou du profil Edge (`lockfile`), fiable même si Edge réutilise un processus.
  Secours : icône « NS » près de l'horloge, avec **Ouvrir** et **Quitter**.
- **Coupure de courant** : au lancement suivant, PostgreSQL termine sa récupération automatiquement.
  Un PostgreSQL resté actif après un arrêt brutal est arrêté puis redémarré proprement.
- **Arrêt de Windows avec l'application ouverte** : fermeture rapide (sans sauvegarde) par le crochet d'arrêt de Java.
- **Sécurité** : tout écoute uniquement sur 127.0.0.1. Le mot de passe de la base (SCRAM) et la clé des sessions
  sont générés au premier lancement dans `C:\NOUTTA\donnees\secrets.properties`.
- **Tri en français** (accents) grâce à la collation ICU `fr-FR`, avec repli automatique si elle est indisponible.
- **Mémoire** : Java plafonné à 384 Mo (SerialGC), PostgreSQL à 64 Mo de cache, 0 Mo quand l'application est fermée.
- **Démarrage** : jar extrait et cache CDS créé au 1ᵉʳ lancement (`C:\NOUTTA\donnees\cache`), ce qui accélère les lancements suivants.
- **Restauration** (menu Démarrer › NOUTTA Facturier › Restaurer une sauvegarde) : copie de sécurité automatique
  des données actuelles, puis `pg_restore` en une seule transaction. En cas d'échec, rien n'est modifié.

## Fabriquer l'installeur

### Avec GitHub Actions (aucun PC Windows nécessaire)

1. Pousser le code : `git push`
2. Sur GitHub : onglet **Actions** › **Installeur Windows** › **Run workflow**
3. Environ 10 minutes plus tard : ouvrir l'exécution › **Artifacts** › **NOUTTA-Facturier-Setup** (zip contenant l'`.exe`)

Pour une version officielle : `git tag v1.1.0 && git push origin v1.1.0`. L'installeur est alors aussi publié
dans l'onglet **Releases** du dépôt.

### Sur un PC Windows

Prérequis : JDK 21 (Temurin), Node 22, Inno Setup 6.

```powershell
powershell -ExecutionPolicy Bypass -File backend\deploy\bureau\construire-installeur.ps1
# options : -Version 1.1.1  -SansTests  -PgZip C:\chemin\postgresql-16.16-2-windows-x64-binaries.zip
```

Résultat : `backend\target\bureau\NOUTTA-Facturier-Setup-<version>.exe`

## Tester le lanceur sous Linux (sans installeur)

```bash
cd ~/projets/noutta-facturier
(cd frontend && npm run build) && (cd backend && ./mvnw -Pavec-frontend clean package)
cd backend && java -Djarmode=tools -jar target/noutta-facturier.jar extract --destination target/bureau-test
java -Dnoutta.dossier=$HOME/noutta-bureau-test -Dnoutta.pgsql=/usr/lib/postgresql/16 \
     -cp target/bureau-test/noutta-facturier.jar cm.noutta.facturier.bureau.Lanceur
```

`noutta.pgsql` est le dossier qui contient `bin/initdb`, `bin/pg_ctl`, etc. Sous Ubuntu ou Mint : `sudo apt install postgresql-16`.
La fenêtre s'ouvre dans Chrome ou Chromium, et Edge s'il est installé.

## Installer chez le client (première installation)

1. Copier `NOUTTA-Facturier-Setup-<version>.exe` sur le PC et le lancer.
   Si Windows affiche « Windows a protégé votre ordinateur », cliquer sur **Informations complémentaires**, puis **Exécuter quand même**.
   L'installeur n'est pas signé par un certificat payant.
2. Terminer : l'application s'ouvre. Se connecter avec `gerant` / `Noutta@2026`, puis choisir un nouveau mot de passe.
3. Paramètres : en-tête de l'entreprise, logo, tarifs d'impression, utilisateurs. Articles : import Excel.
4. Fermer la fenêtre, vérifier qu'une sauvegarde apparaît dans `C:\NOUTTA\sauvegardes`, puis rouvrir.

## Migrer depuis la version serveur (client déjà installé)

Les deux versions utilisent des ports différents : elles peuvent coexister pendant la migration.

1. **Sauvegarder l'ancienne version** : ouvrir `http://localhost:8080`, puis **Paramètres › Sauvegarde › Sauvegarder maintenant**.
   Le fichier arrive dans `C:\NOUTTA\sauvegardes\noutta_AAAAMMJJ_HHMMSS.dump`.
2. **Installer** `NOUTTA-Facturier-Setup-<version>.exe`, puis décocher « Ouvrir NOUTTA Facturier maintenant » à la fin.
3. **Reprendre les données** : menu Démarrer › NOUTTA Facturier › **Restaurer une sauvegarde**, puis choisir le fichier de l'étape 1.
4. **Vérifier** : ouvrir NOUTTA Facturier et se connecter avec les comptes habituels.
   Les documents, le stock, les clients et la numérotation sont repris tels quels.
5. **Désinstaller l'ancienne version**, une fois la vérification faite :
   - clic droit sur `C:\NOUTTA\desinstaller-service.bat`, puis **Exécuter en tant qu'administrateur** ;
   - si une règle de pare-feu a été ajoutée à la main :
     `netsh advfirewall firewall delete rule name="NOUTTA Facturier tous"` (invite de commandes administrateur) ;
   - Paramètres Windows › Applications : désinstaller **PostgreSQL 16** et **Eclipse Temurin JRE** ;
   - supprimer de `C:\NOUTTA` les anciens fichiers : `noutta-facturier.jar`, `noutta-facturier.exe`,
     `noutta-facturier.xml`, les `.bat`, `creer-base.sql` et `config\`.
     **Garder** `donnees`, `sauvegardes` et `logs`.

## Dépannage

| Symptôme | Action |
|---|---|
| « NOUTTA Facturier n'a pas pu démarrer » | Lire la fin de `C:\NOUTTA\logs\lanceur.log`, puis `postgres.log` et `noutta-facturier.log` |
| La fenêtre ne s'ouvre pas mais l'icône « NS » est près de l'horloge | Clic droit sur l'icône › **Ouvrir NOUTTA Facturier** |
| Mot de passe gérant perdu | Fermer l'application, puis lancer depuis une invite de commandes : `"C:\Program Files\NOUTTA Facturier\NOUTTA Facturier.exe"` après avoir défini `set ADMIN_RESET=true`. Le mot de passe redevient `Noutta@2026`. |
| Changer de PC | Sauvegarder, installer sur le nouveau PC, puis **Restaurer une sauvegarde** |
