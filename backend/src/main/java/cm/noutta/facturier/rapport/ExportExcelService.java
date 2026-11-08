package cm.noutta.facturier.rapport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.catalogue.Article;
import cm.noutta.facturier.catalogue.ArticleRepository;
import cm.noutta.facturier.document.Document;
import cm.noutta.facturier.document.DocumentRepository;
import cm.noutta.facturier.document.StatutDocument;
import cm.noutta.facturier.document.TypeDocument;
import lombok.RequiredArgsConstructor;

/**
 * Exports Excel (.xlsx) : documents, stock, rapports. Les montants sont de vrais nombres
 * (format "#,##0", séparateur de milliers selon la langue d'Excel), pour que le gérant puisse refaire ses calculs dans Excel.
 */
@Service
@RequiredArgsConstructor
public class ExportExcelService {

    private static final int LIGNES_MAX = 50_000;
    private static final DateTimeFormatter JJ_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DocumentRepository documents;
    private final ArticleRepository articles;
    private final RapportService rapports;

    @Transactional(readOnly = true)
    public byte[] documents(TypeDocument type, StatutDocument statut, LocalDate du, LocalDate au) {
        List<Document> liste = documents.rechercher(type, statut, null, du == null ? DocumentRepository.DATE_MIN : du, au == null ? DocumentRepository.DATE_MAX : au, "", "TOUS",
                PageRequest.of(0, LIGNES_MAX, Sort.by(Sort.Direction.ASC, "id"))).getContent();
        return classeur(wb -> {
            Feuille f = new Feuille(wb, "Documents", "Numéro", "Type", "Statut", "Date", "Client", "NIU client",
                    "Total HT", "TVA", "Total TTC", "Acompte IR", "Net à payer", "Payé", "Avoirs", "Reste à payer",
                    "Créé par");
            for (Document d : liste) {
                f.ligne(d.getNumero(), d.getType().libelle(), d.getStatut().name(),
                        d.getDateDocument() == null ? "" : JJ_MM_AAAA.format(d.getDateDocument()),
                        d.getClientNom(), d.getClientNiu(), d.getTotalHt(), d.getMontantTva(), d.getTotalTtc(),
                        d.getMontantAcompteIr(), d.getNetAPayer(), d.getMontantPaye(), d.getMontantAvoirs(),
                        d.resteAPayer(), d.getCreePar().getNom());
            }
            f.ajuster();
        });
    }

    @Transactional(readOnly = true)
    public byte[] stock() {
        List<Article> liste = articles.tousActifs();
        return classeur(wb -> {
            Feuille f = new Feuille(wb, "Stock", "Référence", "Désignation", "Catégorie", "Prix HT", "En stock",
                    "Seuil d'alerte", "Valeur HT", "État");
            for (Article a : liste) {
                f.ligne(a.getReference(), a.getDesignation(),
                        a.getCategorie() == null ? "" : a.getCategorie().getLibelle(),
                        a.getPrixHt(), (long) a.getQuantiteStock(), (long) a.getSeuilAlerte(),
                        (long) a.getQuantiteStock() * a.getPrixHt(), a.etatStock().name());
            }
            f.ajuster();
        });
    }

    /** Modèle vide pour l'import du catalogue. */
    public byte[] modeleImportArticles() {
        return classeur(wb -> {
            Feuille f = new Feuille(wb, "Articles", "reference", "designation", "categorie", "prix_ht", "quantite",
                    "seuil_alerte");
            f.ligne("29-004-210078", "Papier Double A 80 g A4, carton de 5 ramettes", "Papeterie", 23000L, 18L, 5L);
            f.ajuster();
        });
    }

    @Transactional(readOnly = true)
    public byte[] rapport(LocalDate du, LocalDate au) {
        RapportService.Synthese s = rapports.synthese(du, au);
        return classeur(wb -> {
            Feuille synthese = new Feuille(wb, "Synthèse", "Indicateur", "Valeur");
            synthese.ligne("Période", JJ_MM_AAAA.format(du) + " au " + JJ_MM_AAAA.format(au));
            synthese.ligne("Chiffre d'affaires TTC (FCFA)", s.chiffreAffairesTtc());
            synthese.ligne("Chiffre d'affaires HT (FCFA)", s.chiffreAffairesHt());
            synthese.ligne("Nombre de ventes", s.nombreVentes());
            synthese.ligne("Panier moyen TTC (FCFA)", s.panierMoyen());
            synthese.ligne("Avoirs émis TTC (FCFA)", s.montantAvoirs());
            synthese.ligne("Impayés à ce jour (FCFA)", s.impayesMontant());
            synthese.ajuster();

            Feuille jours = new Feuille(wb, "Par jour", "Date", "CA TTC", "Ventes");
            rapports.chiffreAffairesParJour(du, au).forEach(p ->
                    jours.ligne(JJ_MM_AAAA.format(p.jour()), p.chiffreAffairesTtc(), p.nombreVentes()));
            jours.ajuster();

            Feuille top = new Feuille(wb, "Articles", "Référence", "Désignation", "Nature", "Quantité", "Montant HT");
            rapports.meilleursArticles(du, au, 100).forEach(a ->
                    top.ligne(a.reference(), a.designation(), a.nature(), a.quantite(), a.montantHt()));
            top.ajuster();

            Feuille modes = new Feuille(wb, "Encaissements", "Mode", "Montant", "Nombre");
            rapports.encaissementsParMode(du, au).forEach(m -> modes.ligne(m.mode(), m.montant(), m.nombre()));
            modes.ajuster();

            Feuille vendeurs = new Feuille(wb, "Vendeurs", "Vendeur", "Ventes", "CA TTC");
            rapports.ventesParVendeur(du, au).forEach(v -> vendeurs.ligne(v.nom(), v.nombreVentes(), v.chiffreAffairesTtc()));
            vendeurs.ajuster();
        });
    }

    // ------------------------------------------------------------------ outils

    private interface Remplissage {
        void remplir(Workbook wb);
    }

    private static byte[] classeur(Remplissage remplissage) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            remplissage.remplir(wb);
            wb.write(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Création du fichier Excel impossible", e);
        }
    }

    /** Feuille avec en-tête en gras, première ligne figée et filtres automatiques. */
    private static final class Feuille {
        private final Sheet sheet;
        private final CellStyle styleMontant;
        private final int colonnes;
        private int index = 1;

        Feuille(Workbook wb, String nom, String... entetes) {
            sheet = wb.createSheet(nom);
            colonnes = entetes.length;
            Font gras = wb.createFont();
            gras.setBold(true);
            CellStyle styleEntete = wb.createCellStyle();
            styleEntete.setFont(gras);
            styleEntete.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            styleEntete.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            styleEntete.setBorderBottom(BorderStyle.THIN);
            styleMontant = wb.createCellStyle();
            styleMontant.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            Row r = sheet.createRow(0);
            for (int i = 0; i < entetes.length; i++) {
                Cell c = r.createCell(i);
                c.setCellValue(entetes[i]);
                c.setCellStyle(styleEntete);
            }
            sheet.createFreezePane(0, 1);
        }

        void ligne(Object... valeurs) {
            Row r = sheet.createRow(index++);
            for (int i = 0; i < valeurs.length; i++) {
                Object v = valeurs[i];
                Cell c = r.createCell(i);
                if (v instanceof Number n) {
                    c.setCellValue(n.doubleValue());
                    c.setCellStyle(styleMontant);
                } else {
                    c.setCellValue(v == null ? "" : v.toString());
                }
            }
        }

        void ajuster() {
            if (index > 1) {
                sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, index - 1, 0, colonnes - 1));
            }
            for (int i = 0; i < colonnes; i++) {
                sheet.setColumnWidth(i, Math.min(60, Math.max(12, largeur(i))) * 256);
            }
        }

        private int largeur(int colonne) {
            int max = 0;
            for (int r = 0; r < index && r < 500; r++) {
                Row row = sheet.getRow(r);
                Cell c = row == null ? null : row.getCell(colonne);
                if (c != null) {
                    max = Math.max(max, c.toString().length() + 2);
                }
            }
            return max;
        }
    }
}
