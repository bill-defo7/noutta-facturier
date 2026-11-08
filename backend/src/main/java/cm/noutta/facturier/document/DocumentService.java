package cm.noutta.facturier.document;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.catalogue.Article;
import cm.noutta.facturier.catalogue.ArticleRepository;
import cm.noutta.facturier.client.Client;
import cm.noutta.facturier.client.ClientRepository;
import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.commun.MontantEnLettres;
import cm.noutta.facturier.commun.Montants;
import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.commun.RessourceIntrouvableException;
import cm.noutta.facturier.document.DocumentDtos.DemandeAvoir;
import cm.noutta.facturier.document.DocumentDtos.DemandeDocument;
import cm.noutta.facturier.document.DocumentDtos.DemandeLigne;
import cm.noutta.facturier.document.DocumentDtos.DemandeLigneAvoir;
import cm.noutta.facturier.document.DocumentDtos.DemandePaiement;
import cm.noutta.facturier.document.DocumentDtos.DemandeVente;
import cm.noutta.facturier.document.DocumentDtos.DocumentReponse;
import cm.noutta.facturier.document.DocumentDtos.DocumentResume;
import cm.noutta.facturier.document.DocumentDtos.LigneReponse;
import cm.noutta.facturier.document.DocumentDtos.PaiementReponse;
import cm.noutta.facturier.impression.TarifImpression;
import cm.noutta.facturier.impression.TarifImpressionRepository;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.parametres.Parametres;
import cm.noutta.facturier.parametres.ParametresService;
import cm.noutta.facturier.stock.StockService;
import cm.noutta.facturier.utilisateur.UtilisateurCourant;
import lombok.RequiredArgsConstructor;

/**
 * Cycle de vie des documents :
 *
 *   BROUILLON ──valider──► VALIDE (numéro attribué, stock sorti pour une vente)
 *       │                     ├── paiements (un ou plusieurs, jusqu'au solde)
 *       └── modifier/supprimer ├── avoir (gérant) : retour en stock, réduit le reste dû
 *                              └── pro forma : conversion en facture
 *
 * Un document validé n'est plus jamais modifié : on le corrige par un avoir.
 */
@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final String CLIENT_DE_PASSAGE = "Client de passage";

    private final DocumentRepository documents;
    private final LigneDocumentRepository lignesDocuments;
    private final PaiementRepository paiements;
    private final ArticleRepository articles;
    private final TarifImpressionRepository tarifs;
    private final ClientRepository clients;
    private final ParametresService parametres;
    private final NumerotationService numerotation;
    private final StockService stock;
    private final UtilisateurCourant courant;
    private final JournalService journal;
    private final Clock horloge;

    // =================================================================== lecture

    @Transactional(readOnly = true)
    public PageReponse<DocumentResume> rechercher(TypeDocument type, StatutDocument statut, Long clientId,
            LocalDate du, LocalDate au, String q, String paiement, Pageable pageable) {
        String texte = q == null || q.isBlank() ? "" : q.trim();
        String filtrePaiement = paiement == null || paiement.isBlank() ? "TOUS" : paiement.toUpperCase();
        return PageReponse.de(documents.rechercher(type, statut, clientId, du == null ? DocumentRepository.DATE_MIN : du, au == null ? DocumentRepository.DATE_MAX : au, texte, filtrePaiement, pageable),
                DocumentResume::de);
    }

    @Transactional(readOnly = true)
    public DocumentReponse lire(Long id) {
        return reponse(chargerAvecLignes(id));
    }

    @Transactional(readOnly = true)
    public Document chargerAvecLignes(Long id) {
        return documents.trouverAvecLignes(id).orElseThrow(() -> new RessourceIntrouvableException("Document", id));
    }

    // ================================================================ brouillons

    @Transactional
    public DocumentReponse creerBrouillon(DemandeDocument demande) {
        Document doc = creer(demande);
        return reponseApresEcriture(doc);
    }

    @Transactional
    public DocumentReponse modifierBrouillon(Long id, DemandeDocument demande) {
        Document doc = verrouiller(id);
        verifierModifiable(doc);
        if (demande.type() == TypeDocument.AVOIR) {
            throw new MetierException("Un avoir se crée depuis la facture concernée.");
        }
        doc.setType(demande.type());
        Parametres p = parametres.charger();
        appliquerEntete(doc, demande, p);
        doc.viderLignes();
        remplirLignes(doc, demande.lignes());
        recalculer(doc);
        return reponseApresEcriture(doc);
    }

    @Transactional
    public void supprimerBrouillon(Long id) {
        Document doc = verrouiller(id);
        verifierModifiable(doc);
        documents.delete(doc);
    }

    // ================================================================ validation

    @Transactional
    public DocumentReponse valider(Long id) {
        Document doc = verrouiller(id);
        valider(doc);
        return reponseApresEcriture(doc);
    }

    /**
     * Vente au comptoir en une seule transaction : brouillon + validation + encaissement.
     * Si une étape échoue (stock insuffisant...), rien n'est enregistré et aucun numéro n'est consommé.
     */
    @Transactional
    public DocumentReponse vendre(DemandeVente vente) {
        if (!vente.document().type().estVente()) {
            throw new MetierException("Une vente au comptoir produit un reçu ou une facture.");
        }
        Document doc = creer(vente.document());
        valider(doc);
        if (vente.paiement() != null) {
            encaisser(doc, vente.paiement());
        }
        return reponseApresEcriture(doc);
    }

    // ================================================================= paiements

    @Transactional
    public DocumentReponse enregistrerPaiement(Long id, DemandePaiement demande) {
        Document doc = verrouiller(id);
        encaisser(doc, demande);
        return reponseApresEcriture(doc);
    }

    // ===================================================================== avoirs

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public DocumentReponse creerAvoir(Long idOrigine, DemandeAvoir demande) {
        Document origine = verrouiller(idOrigine);
        if (!origine.getType().estVente() || origine.estBrouillon()) {
            throw new MetierException("Un avoir ne peut être émis que sur une facture ou un reçu validé.");
        }
        Map<Long, LigneDocument> lignesOrigine = origine.getLignes().stream()
                .collect(Collectors.toMap(LigneDocument::getId, Function.identity()));

        List<DemandeLigneAvoir> demandes = demande.lignes();
        boolean avoirTotal = demandes == null || demandes.isEmpty();
        if (avoirTotal) {
            demandes = origine.getLignes().stream()
                    .map(l -> new DemandeLigneAvoir(l.getId(), (int) restantARendre(l)))
                    .filter(d -> d.quantite() > 0)
                    .toList();
        }

        Document avoir = new Document();
        avoir.setType(TypeDocument.AVOIR);
        avoir.setDocumentOrigine(origine);
        avoir.setClient(origine.getClient());
        avoir.setClientNom(origine.getClientNom());
        avoir.setClientAdresse(origine.getClientAdresse());
        avoir.setClientNiu(origine.getClientNiu());
        avoir.setObjet("Avoir sur " + origine.getType().libelle().toLowerCase() + " N° " + origine.getNumero());
        avoir.setMotif(demande.motif().trim());
        avoir.setTauxTva(origine.getTauxTva());
        avoir.setTauxAcompteIr(origine.getTauxAcompteIr());
        avoir.setAppliqueAcompteIr(origine.isAppliqueAcompteIr());
        avoir.setCreePar(courant.reference());
        avoir.setCreeLe(horloge.instant());

        for (DemandeLigneAvoir d : demandes) {
            LigneDocument lo = lignesOrigine.get(d.ligneOrigineId());
            if (lo == null) {
                throw new MetierException("La ligne " + d.ligneOrigineId() + " n'appartient pas au document "
                        + origine.getNumero() + ".");
            }
            long restant = restantARendre(lo);
            if (d.quantite() > restant) {
                throw new MetierException("Quantité trop élevée pour « " + lo.getDesignation() + " » : "
                        + restant + " au maximum.");
            }
            LigneDocument l = new LigneDocument();
            l.setArticleId(lo.getArticleId());
            l.setTarifImpressionId(lo.getTarifImpressionId());
            l.setLigneOrigineId(lo.getId());
            l.setReference(lo.getReference());
            l.setDesignation(lo.getDesignation());
            l.setQuantite(d.quantite());
            l.setPrixUnitaireHt(lo.getPrixUnitaireHt());
            l.calculerMontant();
            avoir.ajouterLigne(l);
        }
        if (avoir.getLignes().isEmpty()) {
            throw new MetierException("Rien à reprendre : ce document a déjà été entièrement repris par avoir.");
        }
        recalculer(avoir);
        LocalDate aujourdhui = LocalDate.now(horloge);
        avoir.setNumero(numerotation.attribuer(TypeDocument.AVOIR, aujourdhui.getYear()));
        avoir.setDateDocument(aujourdhui);
        avoir.setStatut(StatutDocument.VALIDE);
        avoir.setValidePar(courant.reference());
        avoir.setValideLe(horloge.instant());
        documents.save(avoir);

        for (LigneDocument l : avoir.getLignes()) {
            if (l.getArticleId() != null) {
                stock.retourAvoir(l.getArticleId(), l.getQuantite(), avoir.getId(), avoir.getNumero());
            }
        }
        origine.setMontantAvoirs(origine.getMontantAvoirs() + avoir.getNetAPayer());
        journal.tracer("AVOIR_EMIS", "document", avoir.getId(), avoir.getNumero() + " sur " + origine.getNumero()
                + " : " + Montants.formater(avoir.getNetAPayer()) + " FCFA. Motif : " + avoir.getMotif());
        return reponseApresEcriture(avoir);
    }

    // =========================================================== autres actions

    /** Pro forma acceptée → nouvelle facture (brouillon) aux mêmes prix que ceux annoncés. */
    @Transactional
    public DocumentReponse convertirProforma(Long id) {
        Document pf = chargerAvecLignes(id);
        if (pf.getType() != TypeDocument.PROFORMA || pf.estBrouillon()) {
            throw new MetierException("Seule une pro forma validée peut être convertie en facture.");
        }
        Document facture = new Document();
        facture.setType(TypeDocument.FACTURE);
        facture.setClient(pf.getClient());
        facture.setClientNom(pf.getClientNom());
        facture.setClientAdresse(pf.getClientAdresse());
        facture.setClientNiu(pf.getClientNiu());
        facture.setObjet(pf.getObjet());
        facture.setAppliqueAcompteIr(pf.isAppliqueAcompteIr());
        facture.setMotif("Selon pro forma N° " + pf.getNumero());
        facture.setCreePar(courant.reference());
        facture.setCreeLe(horloge.instant());
        appliquerTaux(facture, parametres.charger());
        for (LigneDocument lo : pf.getLignes()) {
            LigneDocument l = new LigneDocument();
            l.setArticleId(lo.getArticleId());
            l.setTarifImpressionId(lo.getTarifImpressionId());
            l.setReference(lo.getReference());
            l.setDesignation(lo.getDesignation());
            l.setQuantite(lo.getQuantite());
            l.setPrixUnitaireHt(lo.getPrixUnitaireHt());
            l.calculerMontant();
            facture.ajouterLigne(l);
        }
        recalculer(facture);
        documents.save(facture);
        return reponseApresEcriture(facture);
    }

    /** Nouveau brouillon identique, aux prix actuels du catalogue. */
    @Transactional
    public DocumentReponse dupliquer(Long id) {
        Document source = chargerAvecLignes(id);
        if (source.getType() == TypeDocument.AVOIR) {
            throw new MetierException("Un avoir ne peut pas être dupliqué.");
        }
        List<DemandeLigne> lignes = new ArrayList<>();
        for (LigneDocument l : source.getLignes()) {
            boolean ligneLibre = l.getArticleId() == null && l.getTarifImpressionId() == null;
            lignes.add(new DemandeLigne(l.getArticleId(), l.getTarifImpressionId(), l.getReference(),
                    l.getDesignation(), l.getQuantite(), ligneLibre ? l.getPrixUnitaireHt() : null));
        }
        DemandeDocument demande = new DemandeDocument(source.getType(),
                source.getClient() == null ? null : source.getClient().getId(),
                source.getClientNom(), source.getClientAdresse(), source.getClientNiu(), source.getObjet(),
                source.isAppliqueAcompteIr(), lignes);
        return reponseApresEcriture(creer(demande));
    }

    // =================================================================== interne

    private Document creer(DemandeDocument demande) {
        if (demande.type() == TypeDocument.AVOIR) {
            throw new MetierException("Un avoir se crée depuis la facture concernée.");
        }
        Parametres p = parametres.charger();
        Document doc = new Document();
        doc.setType(demande.type());
        doc.setStatut(StatutDocument.BROUILLON);
        doc.setCreePar(courant.reference());
        doc.setCreeLe(horloge.instant());
        appliquerEntete(doc, demande, p);
        remplirLignes(doc, demande.lignes());
        recalculer(doc);
        return documents.save(doc);
    }

    private void valider(Document doc) {
        if (!doc.estBrouillon()) {
            throw new MetierException("Ce document est déjà validé (N° " + doc.getNumero() + ").");
        }
        if (doc.getLignes().isEmpty()) {
            throw new MetierException("Impossible de valider un document sans ligne.");
        }
        if (doc.getType() == TypeDocument.FACTURE && (doc.getClientNom() == null || doc.getClientNom().isBlank())) {
            throw new MetierException("Une facture doit indiquer le client (rubrique « DOIT »).");
        }
        // Les taux en vigueur au moment de la validation s'appliquent
        appliquerTaux(doc, parametres.charger());
        recalculer(doc);

        LocalDate aujourdhui = LocalDate.now(horloge);
        doc.setNumero(numerotation.attribuer(doc.getType(), aujourdhui.getYear()));
        doc.setDateDocument(aujourdhui);
        doc.setStatut(StatutDocument.VALIDE);
        doc.setValidePar(courant.reference());
        doc.setValideLe(horloge.instant());

        if (doc.getType().estVente()) {
            for (LigneDocument l : doc.getLignes()) {
                if (l.getArticleId() != null) {
                    stock.sortieVente(l.getArticleId(), l.getQuantite(), doc.getId(), doc.getNumero());
                }
            }
        }
        journal.tracer("DOCUMENT_VALIDE", "document", doc.getId(),
                doc.getNumero() + " : " + Montants.formater(doc.getNetAPayer()) + " FCFA net");
    }

    private void encaisser(Document doc, DemandePaiement demande) {
        if (!doc.getType().estVente() || doc.estBrouillon()) {
            throw new MetierException("Seule une facture ou un reçu validé peut être encaissé.");
        }
        long reste = doc.resteAPayer();
        if (reste == 0) {
            throw new MetierException("Ce document est déjà soldé.");
        }
        if (demande.montant() > reste) {
            throw new MetierException("Le montant encaissé (" + Montants.formater(demande.montant())
                    + ") dépasse le reste à payer (" + Montants.formater(reste) + " FCFA).");
        }
        Long recu = demande.mode() == ModePaiement.ESPECES ? demande.montantRecu() : null;
        if (recu != null && recu < demande.montant()) {
            throw new MetierException("La somme remise par le client est inférieure au montant encaissé.");
        }
        Paiement p = new Paiement();
        p.setDocument(doc);
        p.setDatePaiement(horloge.instant());
        p.setMontant(demande.montant());
        p.setMontantRecu(recu);
        p.setMode(demande.mode());
        p.setReference(vide(demande.reference()));
        p.setBanque(vide(demande.banque()));
        p.setNumeroCompte(vide(demande.numeroCompte()));
        p.setUtilisateurId(courant.id());
        paiements.save(p);
        doc.setMontantPaye(doc.getMontantPaye() + demande.montant());
        journal.tracer("PAIEMENT", "document", doc.getId(), doc.getNumero() + " : "
                + Montants.formater(demande.montant()) + " FCFA " + demande.mode().libelle());
    }

    private void appliquerEntete(Document doc, DemandeDocument d, Parametres p) {
        Client client = null;
        if (d.clientId() != null) {
            client = clients.findById(d.clientId()).filter(Client::isActif)
                    .orElseThrow(() -> new MetierException("Client introuvable ou désactivé (id " + d.clientId() + ")."));
        }
        doc.setClient(client);
        if (client != null) {
            doc.setClientNom(client.getNom());
            doc.setClientAdresse(client.getAdresse());
            doc.setClientNiu(client.getNiu());
        } else {
            String nom = vide(d.clientNom());
            doc.setClientNom(nom == null && doc.getType() == TypeDocument.RECU ? CLIENT_DE_PASSAGE : nom);
            doc.setClientAdresse(vide(d.clientAdresse()));
            doc.setClientNiu(vide(d.clientNiu()));
        }
        String objet = vide(d.objet());
        doc.setObjet(objet != null ? objet : (doc.getType() == TypeDocument.RECU ? null : p.getObjetParDefaut()));

        boolean irPossible = doc.getType() == TypeDocument.FACTURE || doc.getType() == TypeDocument.PROFORMA;
        boolean ir = d.appliquerAcompteIr() != null ? d.appliquerAcompteIr()
                : client != null && client.isRetientAcompteIr();
        doc.setAppliqueAcompteIr(irPossible && ir);
        appliquerTaux(doc, p);
    }

    private void remplirLignes(Document doc, List<DemandeLigne> demandes) {
        boolean gerant = courant.estGerant();
        for (DemandeLigne d : demandes) {
            LigneDocument l = new LigneDocument();
            if (d.articleId() != null && d.tarifImpressionId() != null) {
                throw new MetierException("Une ligne ne peut pas être à la fois un article et un service.");
            }
            if (d.articleId() != null) {
                Article a = articles.findById(d.articleId()).filter(Article::isActif)
                        .orElseThrow(() -> new MetierException("Article introuvable ou désactivé (id " + d.articleId() + ")."));
                l.setArticleId(a.getId());
                l.setReference(a.getReference());
                l.setDesignation(a.getDesignation());
                l.setPrixUnitaireHt(gerant && d.prixUnitaireHt() != null ? d.prixUnitaireHt() : a.getPrixHt());
            } else if (d.tarifImpressionId() != null) {
                TarifImpression t = tarifs.findById(d.tarifImpressionId()).filter(TarifImpression::isActif)
                        .orElseThrow(() -> new MetierException("Tarif introuvable ou désactivé (id " + d.tarifImpressionId() + ")."));
                l.setTarifImpressionId(t.getId());
                l.setDesignation(t.getLibelle());
                l.setPrixUnitaireHt(gerant && d.prixUnitaireHt() != null ? d.prixUnitaireHt() : t.getPrixUnitaire());
            } else {
                if (!gerant) {
                    throw new MetierException("Seul le gérant peut saisir une ligne hors catalogue.");
                }
                if (vide(d.designation()) == null || d.prixUnitaireHt() == null) {
                    throw new MetierException("Ligne hors catalogue : la désignation et le prix sont obligatoires.");
                }
                l.setReference(vide(d.reference()));
                l.setDesignation(d.designation().trim());
                l.setPrixUnitaireHt(d.prixUnitaireHt());
            }
            l.setQuantite(d.quantite());
            l.calculerMontant();
            doc.ajouterLigne(l);
        }
    }

    private static void appliquerTaux(Document doc, Parametres p) {
        doc.setTauxTva(p.tauxTvaEffectif());
        doc.setTauxAcompteIr(p.getTauxAcompteIr());
    }

    private static void recalculer(Document doc) {
        doc.appliquerTotaux(CalculateurMontants.calculer(
                doc.getLignes().stream().map(LigneDocument::getMontantHt).toList(),
                doc.getTauxTva(), doc.getTauxAcompteIr(), doc.isAppliqueAcompteIr()));
    }

    private long restantARendre(LigneDocument ligneOrigine) {
        return ligneOrigine.getQuantite() - lignesDocuments.quantiteDejaRendue(ligneOrigine.getId());
    }

    private Document verrouiller(Long id) {
        return documents.verrouiller(id).orElseThrow(() -> new RessourceIntrouvableException("Document", id));
    }

    private void verifierModifiable(Document doc) {
        if (!doc.estBrouillon()) {
            throw new MetierException("Le document " + doc.getNumero()
                    + " est validé : il ne peut plus être modifié. Corrigez-le par un avoir.");
        }
        if (!courant.estGerant() && !doc.getCreePar().getId().equals(courant.id())) {
            throw new MetierException("Seul l'auteur de ce brouillon ou le gérant peut le modifier.");
        }
    }

    /** Montant écrit en lettres, selon le réglage (TTC par défaut). */
    public static String montantEnLettres(Document doc, Parametres p) {
        boolean surNet = "NET".equals(p.getMontantLettresBase()) && doc.getMontantAcompteIr() > 0;
        long montant = surNet ? doc.getNetAPayer() : doc.getTotalTtc();
        String mention = surNet ? "net à payer" : (doc.getMontantTva() > 0 ? "TTC" : "hors taxes");
        return MontantEnLettres.pourFacture(montant, mention);
    }

    private DocumentReponse reponseApresEcriture(Document doc) {
        documents.flush(); // version et identifiants à jour dans la réponse
        return reponse(doc);
    }

    private DocumentReponse reponse(Document doc) {
        Parametres p = parametres.charger();
        List<PaiementReponse> listePaiements = paiements.findByDocumentIdOrderByDatePaiementAsc(doc.getId())
                .stream().map(PaiementReponse::de).toList();
        List<DocumentResume> avoirs = doc.getType().estVente()
                ? documents.findByDocumentOrigineIdOrderByIdAsc(doc.getId()).stream().map(DocumentResume::de).toList()
                : List.of();
        Document origine = doc.getDocumentOrigine();
        return new DocumentReponse(
                doc.getId(), doc.getType(), doc.getNumero(), doc.getStatut(), doc.getDateDocument(),
                doc.getClient() == null ? null : doc.getClient().getId(),
                doc.getClientNom(), doc.getClientAdresse(), doc.getClientNiu(), doc.getObjet(),
                doc.getTauxTva(), doc.getTauxAcompteIr(), doc.isAppliqueAcompteIr(),
                doc.getTotalHt(), doc.getMontantTva(), doc.getTotalTtc(), doc.getMontantAcompteIr(),
                doc.getNetAPayer(), doc.getMontantPaye(), doc.getMontantAvoirs(), doc.resteAPayer(),
                doc.statutPaiement(), montantEnLettres(doc, p),
                origine == null ? null : origine.getId(), origine == null ? null : origine.getNumero(),
                doc.getMotif(),
                doc.getCreePar().getNom(), doc.getCreeLe(),
                doc.getValidePar() == null ? null : doc.getValidePar().getNom(), doc.getValideLe(),
                doc.getVersion(),
                doc.getLignes().stream().map(LigneReponse::de).toList(),
                listePaiements, avoirs);
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
