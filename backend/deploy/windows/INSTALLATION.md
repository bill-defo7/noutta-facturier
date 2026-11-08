# Installation chez le client (PC serveur Windows)

Durée : environ 45 minutes. Un seul PC (le plus puissant) sert de serveur ; les autres postes
n'ont besoin que d'un navigateur (Chrome ou Edge).

## Ce qu'il faut apporter (clé USB)

| Fichier | Où le trouver |
| --- | --- |
| Installeur PostgreSQL 16 pour Windows x64 | enterprisedb.com/downloads/postgres-postgresql-downloads |
| Installeur Temurin JRE 17 (MSI, Windows x64) | adoptium.net |
| WinSW-x64.exe (v2.12) | github.com/winsw/winsw/releases |
| `noutta-facturier.jar` (avec le frontend) | `mvnw -Pavec-frontend package` → `target/` |
| Le dossier `deploy/windows/` de ce projet | ce dépôt |

## 1. PostgreSQL

1. Lancer l'installeur PostgreSQL 16. Garder le port **5432**. Noter le mot de passe de l'utilisateur `postgres`.
   Décocher Stack Builder à la fin.
2. Ouvrir une invite de commandes dans `deploy\windows`, modifier `creer-base.sql` (mot de passe), puis :

   ```bat
   "C:\Program Files\PostgreSQL\16\bin\psql.exe" -U postgres -f creer-base.sql
   ```

## 2. Java

Lancer l'installeur Temurin JRE 17 et **cocher « Add to PATH »** et « Set JAVA_HOME ».
Vérifier dans une nouvelle invite de commandes : `java -version`.

## 3. Dossier de l'application

Créer `C:\NOUTTA\` et y copier :

```
C:\NOUTTA\
├── noutta-facturier.jar
├── noutta-facturier.exe        (WinSW-x64.exe renommé)
├── noutta-facturier.xml
├── installer-service.bat
├── desinstaller-service.bat
├── mettre-a-jour.bat
├── sauvegarde-manuelle.bat
├── restaurer-sauvegarde.bat
└── config\
    └── application-prod.yml    (remplir toutes les valeurs < >)
```

## 4. Installer le service

Clic droit sur `installer-service.bat` → **Exécuter en tant qu'administrateur**.
Le script vérifie Java et la configuration, installe le service (démarrage automatique,
redémarrage en cas de panne) et ouvre le port 8080 sur le réseau **privé**.

Au premier démarrage, l'application crée les tables et le compte **gerant**
(mot de passe = `admin.mot-de-passe-initial`), à changer dès la première connexion.

## 5. Réseau

1. Donner une **adresse IP fixe** au PC serveur (réservation DHCP dans le routeur,
   ou IP manuelle, ex. `192.168.1.10`).
2. Vérifier que le réseau Windows est en profil **Privé** (sinon le pare-feu bloque les postes).
3. Sur chaque poste : créer un raccourci vers `http://192.168.1.10:8080` sur le bureau.

## 6. Mise en route

1. Se connecter en `gerant`, changer le mot de passe.
2. Paramètres : vérifier l'en-tête de l'entreprise, ajouter le logo, ajuster la grille d'impression.
3. Utilisateurs : créer un compte par vendeur.
4. Articles : importer le catalogue avec le modèle Excel (bouton « Importer »).
5. Paramètres > Sauvegarde : cliquer « Sauvegarder maintenant » pour vérifier que tout fonctionne.

## Exploitation

| Besoin | Action |
| --- | --- |
| L'application ne répond plus | `services.msc` → NOUTTA Facturier → Redémarrer. Journaux : `C:\NOUTTA\logs\` |
| Sauvegarde | Automatique à 20h dans `C:\NOUTTA\sauvegardes`. **Copier ce dossier chaque semaine sur une clé USB.** |
| Restaurer | `restaurer-sauvegarde.bat chemin\du\fichier.dump` (administrateur) |
| Mettre à jour | Copier le nouveau jar en `noutta-facturier.new.jar`, lancer `mettre-a-jour.bat` |
| Mot de passe oublié (vendeur) | Le gérant le réinitialise dans Paramètres > Utilisateurs |
| Mot de passe gérant oublié | Voir « Dépannage » dans le README du projet |
