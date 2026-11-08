package cm.noutta.facturier.document;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lowagie.text.Chunk;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import cm.noutta.facturier.commun.Montants;
import cm.noutta.facturier.config.AppProperties;
import cm.noutta.facturier.parametres.Parametres;
import cm.noutta.facturier.parametres.ParametresService;
import lombok.RequiredArgsConstructor;

/**
 * Génère les PDF : facture / pro forma / avoir au format A4 (fidèle au modèle NOUTTA),
 * reçu au format A5. Polices standard PDF (Helvetica) : aucun fichier de police à installer.
 */
@Service
@RequiredArgsConstructor
public class DocumentPdfService {

    private static final Color ENCRE = new Color(0x1F, 0x23, 0x29);
    private static final Color DOUX = new Color(0x5F, 0x63, 0x68);
    private static final Color FOND = new Color(0xEE, 0xF0, 0xEC);

    private static final DateTimeFormatter DATE_LONGUE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRENCH);

    private final DocumentService documents;
    private final ParametresService parametres;
    private final PaiementRepository paiements;
    private final AppProperties proprietes;

    public record Pdf(byte[] contenu, String nomFichier) {
    }

    @Transactional(readOnly = true)
    public Pdf generer(Long id) {
        Document doc = documents.chargerAvecLignes(id);
        Parametres p = parametres.charger();
        byte[] contenu;
        try {
            contenu = doc.getType() == TypeDocument.RECU ? recu(doc, p) : documentA4(doc, p);
        } catch (Exception e) {
            throw new IllegalStateException("Génération du PDF impossible : " + e.getMessage(), e);
        }
        String numero = doc.getNumero() == null ? "brouillon-" + doc.getId() : doc.getNumero().replace('/', '-');
        return new Pdf(contenu, doc.getType().name().toLowerCase(Locale.ROOT) + "_" + numero + ".pdf");
    }

    // ====================================================================== A4

    private byte[] documentA4(Document doc, Parametres p) throws Exception {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        com.lowagie.text.Document pdf = new com.lowagie.text.Document(PageSize.A4, 42, 42, 36, 40);
        PdfWriter.getInstance(pdf, sortie);
        pdf.addTitle(titre(doc));
        pdf.addAuthor(p.getRaisonSociale());
        pdf.open();

        pdf.add(enTete(p, 72f, true));
        pdf.add(espace(10));

        // Titre et date
        PdfPTable ligneTitre = tableau(new float[] {3, 2});
        ligneTitre.addCell(cellule(new Phrase(titre(doc), police(13, Font.BOLD)), Element.ALIGN_LEFT));
        String date = doc.getDateDocument() == null ? "Non daté (brouillon)"
                : p.getVille() + ", le " + DATE_LONGUE.format(doc.getDateDocument());
        ligneTitre.addCell(cellule(new Phrase(date, police(10, Font.NORMAL)), Element.ALIGN_RIGHT));
        pdf.add(ligneTitre);
        if (doc.getType() == TypeDocument.AVOIR && doc.getDocumentOrigine() != null) {
            pdf.add(new Paragraph("Sur " + doc.getDocumentOrigine().getType().libelle().toLowerCase(Locale.FRENCH)
                    + " N° " + doc.getDocumentOrigine().getNumero() + (doc.getMotif() == null ? "" : " — Motif : " + doc.getMotif()),
                    police(9.5f, Font.ITALIC, DOUX)));
        }
        pdf.add(espace(10));

        // Client
        PdfPTable client = tableau(new float[] {1.1f, 5});
        ajouterInfoClient(client, "DOIT :", valeur(doc.getClientNom(), "[CLIENT]"), true);
        if (doc.getClientAdresse() != null) {
            ajouterInfoClient(client, "Adresse :", doc.getClientAdresse(), false);
        }
        if (doc.getClientNiu() != null) {
            ajouterInfoClient(client, "NIU client :", doc.getClientNiu(), false);
        }
        if (doc.getObjet() != null) {
            ajouterInfoClient(client, "POUR :", doc.getObjet().toUpperCase(Locale.FRENCH), true);
        }
        pdf.add(client);
        pdf.add(espace(12));

        // Lignes
        PdfPTable lignes = tableau(new float[] {1.55f, 4.6f, 0.7f, 1.35f, 1.6f});
        lignes.setHeaderRows(1);
        for (String entete : List.of("RÉFÉRENCE", "DÉSIGNATION", "QTÉ", "P.U. HT (FCFA)", "MONTANT HT (FCFA)")) {
            PdfPCell c = celluleBordee(entete, police(8.5f, Font.BOLD), Element.ALIGN_CENTER);
            c.setBackgroundColor(FOND);
            lignes.addCell(c);
        }
        for (LigneDocument l : doc.getLignes()) {
            lignes.addCell(celluleBordee(valeur(l.getReference(), ""), police(9, Font.NORMAL), Element.ALIGN_LEFT));
            lignes.addCell(celluleBordee(l.getDesignation().toUpperCase(Locale.FRENCH), police(9, Font.NORMAL), Element.ALIGN_LEFT));
            lignes.addCell(celluleBordee(String.valueOf(l.getQuantite()), police(9, Font.NORMAL), Element.ALIGN_CENTER));
            lignes.addCell(celluleBordee(Montants.formater(l.getPrixUnitaireHt()), police(9, Font.NORMAL), Element.ALIGN_RIGHT));
            lignes.addCell(celluleBordee(Montants.formater(l.getMontantHt()), police(9, Font.NORMAL), Element.ALIGN_RIGHT));
        }
        pdf.add(lignes);
        pdf.add(espace(10));

        // Totaux
        PdfPTable totaux = new PdfPTable(new float[] {3.2f, 1.6f});
        totaux.setWidthPercentage(55);
        totaux.setHorizontalAlignment(Element.ALIGN_RIGHT);
        boolean avecTva = doc.getTauxTva().signum() > 0;
        ligneTotal(totaux, "MONTANT H.T", doc.getTotalHt(), false);
        if (avecTva) {
            ligneTotal(totaux, "TVA (" + Montants.formaterTaux(doc.getTauxTva()) + " %)", doc.getMontantTva(), false);
            ligneTotal(totaux, "MONTANT TTC", doc.getTotalTtc(), !doc.isAppliqueAcompteIr());
        }
        if (doc.isAppliqueAcompteIr()) {
            ligneTotal(totaux, "Acompte / IR (Mt HT × " + Montants.formaterTaux(doc.getTauxAcompteIr()) + " %)",
                    doc.getMontantAcompteIr(), false);
            ligneTotal(totaux, "MONTANT NET À PAYER", doc.getNetAPayer(), true);
        } else if (!avecTva) {
            ligneTotal(totaux, "MONTANT À PAYER", doc.getNetAPayer(), true);
        }
        pdf.add(totaux);
        pdf.add(espace(12));

        // Arrêté en lettres
        String arrete = switch (doc.getType()) {
            case AVOIR -> "ARRÊTÉ LE PRÉSENT AVOIR À LA SOMME DE :";
            case PROFORMA -> "ARRÊTÉE LA PRÉSENTE FACTURE PRO FORMA À LA SOMME DE :";
            default -> "ARRÊTÉ LA PRÉSENTE FACTURE À LA SOMME DE :";
        };
        pdf.add(new Paragraph(arrete, police(10, Font.BOLD)));
        pdf.add(new Paragraph(DocumentService.montantEnLettres(doc, p), police(10, Font.NORMAL)));
        pdf.add(espace(16));

        // Paiement et signature
        PdfPTable bas = tableau(new float[] {1, 1});
        bas.setSpacingBefore(4);
        bas.addCell(doc.getType() == TypeDocument.FACTURE ? cadrePaiement(doc) : cellule(new Phrase(""), Element.ALIGN_LEFT));
        PdfPCell signature = new PdfPCell();
        signature.setBorderColor(ENCRE);
        signature.setMinimumHeight(110);
        signature.setPadding(8);
        Paragraph fournisseur = new Paragraph("LE FOURNISSEUR", police(10, Font.BOLD));
        fournisseur.setAlignment(Element.ALIGN_CENTER);
        Paragraph cachet = new Paragraph("Signature et cachet", police(9, Font.NORMAL, DOUX));
        cachet.setAlignment(Element.ALIGN_CENTER);
        signature.addElement(fournisseur);
        signature.addElement(cachet);
        bas.addCell(signature);
        pdf.add(bas);

        if (p.getMentionBasPage() != null) {
            pdf.add(espace(14));
            Paragraph mention = new Paragraph(p.getMentionBasPage(), police(8.5f, Font.ITALIC, DOUX));
            mention.setAlignment(Element.ALIGN_CENTER);
            pdf.add(mention);
        }
        if (doc.estBrouillon()) {
            pdf.add(espace(8));
            Paragraph avert = new Paragraph("BROUILLON — DOCUMENT SANS VALEUR", police(11, Font.BOLD, new Color(0xA1, 0x28, 0x1F)));
            avert.setAlignment(Element.ALIGN_CENTER);
            pdf.add(avert);
        }
        pdf.close();
        return sortie.toByteArray();
    }

    private PdfPCell cadrePaiement(Document doc) {
        List<Paiement> liste = paiements.findByDocumentIdOrderByDatePaiementAsc(doc.getId());
        PdfPCell c = new PdfPCell();
        c.setBorderColor(ENCRE);
        c.setPadding(8);
        c.addElement(new Paragraph("Mode de paiement (cocher) — Paiement comptant", police(9, Font.BOLD)));
        for (ModePaiement mode : ModePaiement.values()) {
            boolean utilise = liste.stream().anyMatch(pa -> pa.getMode() == mode);
            c.addElement(new Paragraph((utilise ? "[X] " : "[  ] ") + mode.libelle(), police(9, Font.NORMAL)));
        }
        Paiement virement = liste.stream().filter(pa -> pa.getBanque() != null || pa.getNumeroCompte() != null)
                .findFirst().orElse(null);
        c.addElement(new Paragraph("Banque : " + (virement != null && virement.getBanque() != null
                ? virement.getBanque() : "______________________"), police(9, Font.NORMAL)));
        c.addElement(new Paragraph("N° de compte : " + (virement != null && virement.getNumeroCompte() != null
                ? virement.getNumeroCompte() : "_________________"), police(9, Font.NORMAL)));
        return c;
    }

    // ===================================================================== A5

    private byte[] recu(Document doc, Parametres p) throws Exception {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        com.lowagie.text.Document pdf = new com.lowagie.text.Document(PageSize.A5, 28, 28, 26, 26);
        PdfWriter.getInstance(pdf, sortie);
        pdf.addTitle(titre(doc));
        pdf.open();

        pdf.add(enTete(p, 46f, false));
        pdf.add(espace(8));

        PdfPTable ligneTitre = tableau(new float[] {1, 1});
        ligneTitre.addCell(cellule(new Phrase(titre(doc), police(11, Font.BOLD)), Element.ALIGN_LEFT));
        String date = doc.getValideLe() == null ? "Brouillon"
                : DATE_HEURE.format(doc.getValideLe().atZone(ZoneId.of(proprietes.fuseauHoraire())));
        ligneTitre.addCell(cellule(new Phrase(date, police(8.5f, Font.NORMAL)), Element.ALIGN_RIGHT));
        pdf.add(ligneTitre);
        if (doc.getClientNom() != null && !"Client de passage".equals(doc.getClientNom())) {
            pdf.add(new Paragraph("Client : " + doc.getClientNom(), police(8.5f, Font.NORMAL)));
        }
        pdf.add(espace(6));

        PdfPTable lignes = tableau(new float[] {4.2f, 0.8f, 1.3f, 1.5f});
        lignes.setHeaderRows(1);
        for (String entete : List.of("Désignation", "Qté", "P.U. HT", "Montant HT")) {
            PdfPCell c = celluleBordee(entete, police(7.5f, Font.BOLD), Element.ALIGN_CENTER);
            c.setBackgroundColor(FOND);
            lignes.addCell(c);
        }
        for (LigneDocument l : doc.getLignes()) {
            lignes.addCell(celluleBordee(l.getDesignation(), police(8, Font.NORMAL), Element.ALIGN_LEFT));
            lignes.addCell(celluleBordee(String.valueOf(l.getQuantite()), police(8, Font.NORMAL), Element.ALIGN_CENTER));
            lignes.addCell(celluleBordee(Montants.formater(l.getPrixUnitaireHt()), police(8, Font.NORMAL), Element.ALIGN_RIGHT));
            lignes.addCell(celluleBordee(Montants.formater(l.getMontantHt()), police(8, Font.NORMAL), Element.ALIGN_RIGHT));
        }
        pdf.add(lignes);
        pdf.add(espace(6));

        PdfPTable totaux = new PdfPTable(new float[] {2.4f, 1.4f});
        totaux.setWidthPercentage(62);
        totaux.setHorizontalAlignment(Element.ALIGN_RIGHT);
        if (doc.getTauxTva().signum() > 0) {
            ligneTotal(totaux, "Total HT", doc.getTotalHt(), false);
            ligneTotal(totaux, "TVA " + Montants.formaterTaux(doc.getTauxTva()) + " %", doc.getMontantTva(), false);
        }
        ligneTotal(totaux, "TOTAL À PAYER (FCFA)", doc.getNetAPayer(), true);
        pdf.add(totaux);
        pdf.add(espace(8));

        for (Paiement pa : paiements.findByDocumentIdOrderByDatePaiementAsc(doc.getId())) {
            String texte = "Payé : " + Montants.formater(pa.getMontant()) + " FCFA — " + pa.getMode().libelle();
            if (pa.getMontantRecu() != null) {
                texte += "   (reçu " + Montants.formater(pa.getMontantRecu()) + ", rendu "
                        + Montants.formater(pa.monnaieRendue()) + ")";
            }
            pdf.add(new Paragraph(texte, police(8.5f, Font.NORMAL)));
        }
        if (doc.resteAPayer() > 0) {
            pdf.add(new Paragraph("Reste à payer : " + Montants.formater(doc.resteAPayer()) + " FCFA",
                    police(9, Font.BOLD)));
        }
        pdf.add(espace(10));
        Paragraph merci = new Paragraph("Merci de votre visite.", police(9, Font.ITALIC, DOUX));
        merci.setAlignment(Element.ALIGN_CENTER);
        pdf.add(merci);
        if (p.getMentionBasPage() != null) {
            Paragraph mention = new Paragraph(p.getMentionBasPage(), police(7.5f, Font.ITALIC, DOUX));
            mention.setAlignment(Element.ALIGN_CENTER);
            pdf.add(mention);
        }
        pdf.close();
        return sortie.toByteArray();
    }

    // ================================================================= communs

    private PdfPTable enTete(Parametres p, float tailleLogo, boolean complet) {
        PdfPTable t = tableau(complet ? new float[] {1.2f, 5} : new float[] {1, 5});
        PdfPCell celluleLogo = new PdfPCell();
        celluleLogo.setBorder(Rectangle.BOTTOM);
        celluleLogo.setBorderWidthBottom(complet ? 1.6f : 1f);
        celluleLogo.setBorderColor(ENCRE);
        celluleLogo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        celluleLogo.setPaddingBottom(8);
        if (p.getLogo() != null) {
            try {
                Image logo = Image.getInstance(p.getLogo());
                logo.scaleToFit(tailleLogo, tailleLogo);
                celluleLogo.addElement(logo);
            } catch (Exception e) {
                celluleLogo.addElement(new Phrase(""));
            }
        }
        t.addCell(celluleLogo);

        PdfPCell infos = new PdfPCell();
        infos.setBorder(Rectangle.BOTTOM);
        infos.setBorderWidthBottom(complet ? 1.6f : 1f);
        infos.setBorderColor(ENCRE);
        infos.setPaddingBottom(8);
        infos.setVerticalAlignment(Element.ALIGN_MIDDLE);
        ajouterCentre(infos, p.getRaisonSociale(), police(complet ? 20 : 13, Font.BOLD));
        if (complet && p.getActivites() != null) {
            ajouterCentre(infos, p.getActivites(), police(8, Font.ITALIC, DOUX));
        }
        String identifiants = joindre(" | ",
                p.getRc(), p.getNiu() == null ? null : "NUI : " + p.getNiu(), p.getBoitePostale());
        if (!identifiants.isEmpty()) {
            ajouterCentre(infos, identifiants, police(complet ? 9 : 7.5f, Font.NORMAL));
        }
        String contact = joindre(" | ",
                p.getEmail() == null ? null : "Email : " + p.getEmail(),
                p.getTelephone1() == null ? null : "Tél. : " + joindre(" / ", p.getTelephone1(), p.getTelephone2()));
        if (!contact.isEmpty()) {
            ajouterCentre(infos, contact, police(complet ? 9 : 7.5f, Font.NORMAL));
        }
        t.addCell(infos);
        return t;
    }

    private static String titre(Document doc) {
        String numero = doc.getNumero() == null ? "(brouillon)" : "N° " + doc.getNumero();
        return switch (doc.getType()) {
            case FACTURE -> "FACTURE " + numero;
            case PROFORMA -> "FACTURE PRO FORMA " + numero;
            case AVOIR -> "AVOIR " + numero;
            case RECU -> "REÇU " + numero;
        };
    }

    private static void ajouterInfoClient(PdfPTable t, String libelle, String valeur, boolean gras) {
        t.addCell(cellule(new Phrase(libelle, police(10, gras ? Font.BOLD : Font.NORMAL)), Element.ALIGN_LEFT));
        t.addCell(cellule(new Phrase(valeur, police(10, gras ? Font.BOLD : Font.NORMAL)), Element.ALIGN_LEFT));
    }

    private static void ligneTotal(PdfPTable t, String libelle, long montant, boolean fort) {
        Font f = police(9.5f, fort ? Font.BOLD : Font.NORMAL);
        PdfPCell l = celluleBordee(libelle, f, Element.ALIGN_LEFT);
        PdfPCell m = celluleBordee(Montants.formater(montant), f, Element.ALIGN_RIGHT);
        if (fort) {
            l.setBackgroundColor(FOND);
            m.setBackgroundColor(FOND);
        }
        t.addCell(l);
        t.addCell(m);
    }

    private static PdfPTable tableau(float[] largeurs) {
        PdfPTable t = new PdfPTable(largeurs);
        t.setWidthPercentage(100);
        return t;
    }

    private static PdfPCell cellule(Phrase contenu, int alignement) {
        PdfPCell c = new PdfPCell(contenu);
        c.setBorder(Rectangle.NO_BORDER);
        c.setHorizontalAlignment(alignement);
        c.setPaddingBottom(4);
        return c;
    }

    private static PdfPCell celluleBordee(String texte, Font police, int alignement) {
        PdfPCell c = new PdfPCell(new Phrase(texte, police));
        c.setBorderColor(ENCRE);
        c.setBorderWidth(0.6f);
        c.setHorizontalAlignment(alignement);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setPadding(5);
        return c;
    }

    private static void ajouterCentre(PdfPCell cellule, String texte, Font police) {
        Paragraph p = new Paragraph(texte, police);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingAfter(2);
        cellule.addElement(p);
    }

    private static Paragraph espace(float hauteur) {
        Paragraph p = new Paragraph(new Chunk(" ", police(1, Font.NORMAL)));
        p.setSpacingAfter(hauteur);
        return p;
    }

    private static Font police(float taille, int style) {
        return police(taille, style, ENCRE);
    }

    private static Font police(float taille, int style, Color couleur) {
        return new Font(Font.HELVETICA, taille, style, couleur);
    }

    private static String valeur(String s, String parDefaut) {
        return s == null || s.isBlank() ? parDefaut : s;
    }

    private static String joindre(String separateur, String... morceaux) {
        StringBuilder sb = new StringBuilder();
        for (String m : morceaux) {
            if (m != null && !m.isBlank()) {
                if (sb.length() > 0) {
                    sb.append(separateur);
                }
                sb.append(m);
            }
        }
        return sb.toString();
    }
}
