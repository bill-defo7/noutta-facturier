package cm.noutta.facturier.catalogue;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import cm.noutta.facturier.catalogue.CatalogueDtos.ErreurImport;
import cm.noutta.facturier.catalogue.CatalogueDtos.RapportImport;
import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.stock.StockService;
import lombok.RequiredArgsConstructor;

/**
 * Import du catalogue depuis Excel (première feuille, première ligne = en-têtes).
 * Colonnes reconnues (ordre libre, accents et majuscules ignorés) :
 *   reference*, designation*, categorie, prix_ht*, quantite, seuil_alerte
 *
 * - Article nouveau : créé, avec sa quantité comme stock initial.
 * - Référence existante : désignation, catégorie, prix et seuil mis à jour ;
 *   le stock n'est PAS modifié (utiliser une entrée de stock ou un inventaire).
 * Les lignes en erreur sont listées ; les autres sont importées.
 */
@Service
@RequiredArgsConstructor
public class ImportArticlesService {

    private static final int LIGNES_MAX = 5000;

    private final ArticleRepository articles;
    private final CategorieRepository categories;
    private final StockService stock;
    private final JournalService journal;
    private final Clock horloge;

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public RapportImport importer(MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new MetierException("Aucun fichier reçu.");
        }
        try (InputStream in = fichier.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            return importer(wb.getSheetAt(0));
        } catch (IOException | RuntimeException e) {
            if (e instanceof MetierException me) {
                throw me;
            }
            throw new MetierException("Fichier illisible : utilisez un fichier Excel (.xlsx) basé sur le modèle.");
        }
    }

    private RapportImport importer(Sheet feuille) {
        DataFormatter formatteur = new DataFormatter(Locale.FRENCH);
        Row entete = feuille.getRow(feuille.getFirstRowNum());
        if (entete == null) {
            throw new MetierException("Le fichier est vide.");
        }
        Map<String, Integer> colonnes = new HashMap<>();
        for (Cell c : entete) {
            colonnes.put(normaliser(formatteur.formatCellValue(c)), c.getColumnIndex());
        }
        for (String obligatoire : List.of("reference", "designation", "prix_ht")) {
            if (!colonnes.containsKey(obligatoire)) {
                throw new MetierException("Colonne obligatoire manquante : " + obligatoire
                        + ". Téléchargez le modèle d'import.");
            }
        }
        int crees = 0;
        int misAJour = 0;
        List<ErreurImport> erreurs = new ArrayList<>();
        Map<String, Categorie> cacheCategories = new HashMap<>();
        int derniere = Math.min(feuille.getLastRowNum(), feuille.getFirstRowNum() + LIGNES_MAX);

        for (int i = feuille.getFirstRowNum() + 1; i <= derniere; i++) {
            Row r = feuille.getRow(i);
            int numeroLigne = i + 1;
            String reference = texte(r, colonnes.get("reference"), formatteur);
            String designation = texte(r, colonnes.get("designation"), formatteur);
            if (reference == null && designation == null) {
                continue; // ligne vide
            }
            try {
                if (reference == null || designation == null) {
                    throw new MetierException("référence et désignation obligatoires");
                }
                long prix = nombre(r, colonnes.get("prix_ht"), formatteur, "prix_ht", true);
                int quantite = (int) nombre(r, colonnes.get("quantite"), formatteur, "quantite", false);
                int seuil = (int) nombre(r, colonnes.get("seuil_alerte"), formatteur, "seuil_alerte", false);
                String libelleCategorie = texte(r, colonnes.get("categorie"), formatteur);
                Categorie categorie = libelleCategorie == null ? null
                        : cacheCategories.computeIfAbsent(libelleCategorie.toLowerCase(Locale.FRENCH),
                                cle -> categories.trouverParLibelle(libelleCategorie)
                                        .orElseGet(() -> categories.save(new Categorie(libelleCategorie))));

                Article a = articles.trouverParReference(reference).orElse(null);
                if (a == null) {
                    a = new Article();
                    a.setReference(reference);
                    a.setDesignation(designation);
                    a.setCategorie(categorie);
                    a.setPrixHt(prix);
                    a.setSeuilAlerte(seuil);
                    a.setQuantiteStock(0);
                    articles.saveAndFlush(a);
                    if (quantite > 0) {
                        stock.entree(a.getId(), quantite, null, "Stock initial (import Excel)");
                    }
                    crees++;
                } else {
                    a.setDesignation(designation);
                    if (categorie != null) {
                        a.setCategorie(categorie);
                    }
                    a.setPrixHt(prix);
                    a.setSeuilAlerte(seuil);
                    a.setActif(true);
                    a.setModifieLe(horloge.instant());
                    misAJour++;
                }
            } catch (MetierException e) {
                erreurs.add(new ErreurImport(numeroLigne, e.getMessage()));
            }
        }
        journal.tracer("IMPORT_ARTICLES", "article", null,
                crees + " créé(s), " + misAJour + " mis à jour, " + erreurs.size() + " erreur(s)");
        return new RapportImport(crees, misAJour, erreurs);
    }

    private static String texte(Row r, Integer colonne, DataFormatter f) {
        if (r == null || colonne == null) {
            return null;
        }
        Cell c = r.getCell(colonne);
        String v = c == null ? "" : f.formatCellValue(c).trim();
        return v.isEmpty() ? null : v;
    }

    private static long nombre(Row r, Integer colonne, DataFormatter f, String nom, boolean obligatoire) {
        String v = texte(r, colonne, f);
        if (v == null) {
            if (obligatoire) {
                throw new MetierException(nom + " obligatoire");
            }
            return 0;
        }
        String chiffres = v.replaceAll("[\\s\\u00A0\\u202F]", "").replace(",", ".");
        try {
            double d = Double.parseDouble(chiffres);
            if (d < 0) {
                throw new MetierException(nom + " ne peut pas être négatif");
            }
            return Math.round(d);
        } catch (NumberFormatException e) {
            throw new MetierException(nom + " invalide : « " + v + " »");
        }
    }

    private static String normaliser(String entete) {
        String sansAccents = Normalizer.normalize(entete, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String n = sansAccents.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        return switch (n) {
            case "ref", "reference" -> "reference";
            case "designation", "libelle", "article" -> "designation";
            case "categorie", "famille" -> "categorie";
            case "prix", "prix_ht", "pu_ht", "prix_unitaire_ht" -> "prix_ht";
            case "quantite", "qte", "stock", "quantite_stock" -> "quantite";
            case "seuil", "seuil_alerte", "alerte" -> "seuil_alerte";
            default -> n;
        };
    }
}
