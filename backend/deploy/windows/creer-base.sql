-- Création de l'utilisateur et de la base NOUTTA (à exécuter UNE fois, en tant que postgres).
-- "C:\Program Files\PostgreSQL\16\bin\psql.exe" -U postgres -f creer-base.sql
-- Remplacez <MOT_DE_PASSE_BASE> par le même mot de passe que dans config\application-prod.yml.

CREATE ROLE noutta WITH LOGIN PASSWORD '<MOT_DE_PASSE_BASE>';
CREATE DATABASE noutta_facturier OWNER noutta ENCODING 'UTF8' TEMPLATE template0;
