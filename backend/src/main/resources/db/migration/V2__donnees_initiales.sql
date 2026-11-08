-- =====================================================================
-- Données initiales. Les prix et quantités sont des VALEURS D'EXEMPLE,
-- à remplacer par le gérant depuis l'application (Paramètres, Articles).
-- Le compte gérant est créé au premier démarrage par l'application
-- (voir app.admin dans application.yml), pas ici : aucun mot de passe
-- n'est stocké dans les scripts.
-- =====================================================================

INSERT INTO parametres (
    id, raison_sociale, activites, rc, niu, boite_postale, ville, email, telephone1, telephone2,
    tva_active, taux_tva, taux_acompte_ir, objet_par_defaut
) VALUES (
    1,
    'NOUTTA SARL',
    'Paiement en ligne ; Commerce général ; Prestations de services ; Déclaration en douanes, Import-Export ; BTP ; Transport & Logistique ; Agriculture, Élevage ; Cabinet-conseil / audit',
    'RC/EBW/2024/B/199',
    'M012416347908U',
    'BP : 30 Ambam',
    'Ambam',
    'noutta.cm@gmail.com',
    '671 223 244',
    '696 117 574',
    TRUE, 19.25, 5.50,
    'FOURNITURES DE MATÉRIELS DE BUREAU'
);

INSERT INTO categorie (libelle) VALUES
    ('Papeterie'), ('Écriture'), ('Classement'), ('Bureau');

INSERT INTO article (reference, designation, categorie_id, prix_ht, quantite_stock, seuil_alerte)
SELECT v.reference, v.designation, c.id, v.prix_ht, v.quantite, v.seuil
FROM (VALUES
    (1, '29-004-210078', 'Papier Double A 80 g A4, carton de 5 ramettes de 500 feuilles', 'Papeterie', 23000, 18, 5),
    (2, '29-004-210012', 'Ramette papier A4 80 g, 500 feuilles', 'Papeterie', 4800, 64, 20),
    (3, '29-003-210059', 'Stylo à bille Cristal original BIC, paquet de 50', 'Écriture', 4210, 42, 10),
    (4, '29-003-210088', 'Crayon à papier HB, boîte de 12', 'Écriture', 1200, 9, 10),
    (5, '29-003-210003', 'Agrafeuse métallique 13 cm, gris/noir', 'Bureau', 5460, 3, 5),
    (6, '29-002-110014', 'Cahier 200 pages, grand format', 'Papeterie', 650, 120, 30),
    (7, '29-002-110021', 'Cahier 100 pages, petit format', 'Papeterie', 300, 0, 30),
    (8, '29-005-310006', 'Classeur à levier A4, dos 8 cm', 'Classement', 1800, 25, 10)
) AS v (ordre, reference, designation, categorie, prix_ht, quantite, seuil)
JOIN categorie c ON c.libelle = v.categorie
ORDER BY v.ordre;

INSERT INTO tarif_impression (categorie, libelle, couleur, format, recto_verso, prix_unitaire, unite, ordre) VALUES
    ('IMPRESSION', 'Impression N/B A4 recto',          'NB',      'A4', FALSE,  25, 'PAGE', 10),
    ('IMPRESSION', 'Impression N/B A4 recto-verso',    'NB',      'A4', TRUE,   40, 'PAGE', 20),
    ('IMPRESSION', 'Impression N/B A3 recto',          'NB',      'A3', FALSE,  50, 'PAGE', 30),
    ('IMPRESSION', 'Impression couleur A4 recto',      'COULEUR', 'A4', FALSE, 100, 'PAGE', 40),
    ('IMPRESSION', 'Impression couleur A4 recto-verso','COULEUR', 'A4', TRUE,  180, 'PAGE', 50),
    ('IMPRESSION', 'Impression couleur A3 recto',      'COULEUR', 'A3', FALSE, 200, 'PAGE', 60);

INSERT INTO tarif_impression (categorie, libelle, prix_unitaire, unite, ordre) VALUES
    ('FINITION', 'Reliure spirale',  500, 'DOCUMENT', 100),
    ('FINITION', 'Plastification A4', 300, 'FEUILLE', 110);
