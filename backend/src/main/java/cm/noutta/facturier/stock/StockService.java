package cm.noutta.facturier.stock;

import java.time.Clock;
import java.time.Instant;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.catalogue.Article;
import cm.noutta.facturier.catalogue.ArticleRepository;
import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.commun.RessourceIntrouvableException;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.utilisateur.UtilisateurCourant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

/**
 * Seul point de modification du stock. Chaque opération :
 * 1. modifie la quantité de façon atomique en base (pas de "lecture puis écriture"),
 * 2. enregistre un mouvement avec le stock obtenu, pour un historique toujours juste.
 */
@Service
@RequiredArgsConstructor
public class StockService {

    private final ArticleRepository articles;
    private final MouvementStockRepository mouvements;
    private final UtilisateurCourant courant;
    private final JournalService journal;
    private final EntityManager em;
    private final Clock horloge;

    public record MouvementReponse(Long id, Long articleId, String reference, String designation,
            TypeMouvement type, int quantite, int stockApres, String motif, String fournisseur,
            Long documentId, Long utilisateurId, Instant date) {

        static MouvementReponse de(MouvementStock m) {
            return new MouvementReponse(m.getId(), m.getArticle().getId(), m.getArticle().getReference(),
                    m.getArticle().getDesignation(), m.getType(), m.getQuantite(), m.getStockApres(),
                    m.getMotif(), m.getFournisseur(), m.getDocumentId(), m.getUtilisateurId(), m.getCreeLe());
        }
    }

    /** Sortie pour une vente : échoue proprement si le stock est insuffisant. */
    @Transactional
    public void sortieVente(Long articleId, int quantite, Long documentId, String numeroDocument) {
        if (articles.retirer(articleId, quantite) == 0) {
            Article a = charger(articleId);
            int disponible = articles.quantiteEnBase(articleId);
            throw new MetierException("Stock insuffisant pour « " + a.getDesignation() + " » : "
                    + disponible + " disponible(s), " + quantite + " demandé(s).");
        }
        tracer(articleId, TypeMouvement.SORTIE, -quantite, "Vente " + numeroDocument, null, documentId);
    }

    /** Retour en stock suite à un avoir. */
    @Transactional
    public void retourAvoir(Long articleId, int quantite, Long documentId, String numeroAvoir) {
        articles.ajouter(articleId, quantite);
        tracer(articleId, TypeMouvement.RETOUR, quantite, "Avoir " + numeroAvoir, null, documentId);
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public MouvementReponse entree(Long articleId, int quantite, String fournisseur, String motif) {
        if (quantite <= 0) {
            throw new MetierException("La quantité reçue doit être positive.");
        }
        charger(articleId);
        articles.ajouter(articleId, quantite);
        MouvementStock m = tracer(articleId, TypeMouvement.ENTREE, quantite,
                motif == null || motif.isBlank() ? "Réception de marchandise" : motif.trim(),
                fournisseur == null || fournisseur.isBlank() ? null : fournisseur.trim(), null);
        return MouvementReponse.de(m);
    }

    /** Inventaire : fixe la quantité réelle comptée en rayon. */
    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public MouvementReponse ajustement(Long articleId, int quantiteComptee, String motif) {
        if (quantiteComptee < 0) {
            throw new MetierException("La quantité comptée ne peut pas être négative.");
        }
        Article a = em.find(Article.class, articleId, LockModeType.PESSIMISTIC_WRITE);
        if (a == null) {
            throw new RessourceIntrouvableException("Article", articleId);
        }
        em.refresh(a);
        int ecart = quantiteComptee - a.getQuantiteStock();
        if (ecart == 0) {
            throw new MetierException("Aucun écart : le stock enregistré est déjà de " + quantiteComptee + ".");
        }
        if (ecart > 0) {
            articles.ajouter(articleId, ecart);
        } else {
            articles.retirer(articleId, -ecart);
        }
        String raison = motif == null || motif.isBlank() ? "Inventaire" : motif.trim();
        MouvementStock m = tracer(articleId, TypeMouvement.AJUSTEMENT, ecart, raison, null, null);
        journal.tracer("STOCK_AJUSTE", "article", articleId, a.getReference() + " écart " + ecart + " (" + raison + ")");
        return MouvementReponse.de(m);
    }

    @Transactional(readOnly = true)
    public PageReponse<MouvementReponse> historique(Long articleId, Pageable pageable) {
        return PageReponse.de(mouvements.rechercher(articleId, pageable), MouvementReponse::de);
    }

    private MouvementStock tracer(Long articleId, TypeMouvement type, int quantite, String motif,
            String fournisseur, Long documentId) {
        Article article = charger(articleId);
        // La mise à jour en masse ne passe pas par la session JPA : on recharge l'article
        em.refresh(article);
        MouvementStock m = new MouvementStock();
        m.setArticle(article);
        m.setType(type);
        m.setQuantite(quantite);
        m.setStockApres(article.getQuantiteStock());
        m.setMotif(motif);
        m.setFournisseur(fournisseur);
        m.setDocumentId(documentId);
        m.setUtilisateurId(courant.id());
        m.setCreeLe(horloge.instant());
        return mouvements.save(m);
    }

    private Article charger(Long id) {
        return articles.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Article", id));
    }
}
