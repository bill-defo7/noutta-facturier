package cm.noutta.facturier.catalogue;

import java.time.Clock;
import java.util.List;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.catalogue.CatalogueDtos.ArticleReponse;
import cm.noutta.facturier.catalogue.CatalogueDtos.CategorieReponse;
import cm.noutta.facturier.catalogue.CatalogueDtos.CreationArticle;
import cm.noutta.facturier.catalogue.CatalogueDtos.ModificationArticle;
import cm.noutta.facturier.catalogue.CatalogueDtos.StatistiquesReponse;
import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.commun.Montants;
import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.commun.RessourceIntrouvableException;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.stock.StockService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CatalogueService {

    private final ArticleRepository articles;
    private final CategorieRepository categories;
    private final StockService stock;
    private final JournalService journal;
    private final Clock horloge;

    // ----------------------------------------------------------------- catégories

    @Transactional(readOnly = true)
    public List<CategorieReponse> categories() {
        return categories.findAllByOrderByLibelleAsc().stream().map(CategorieReponse::de).toList();
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public CategorieReponse creerCategorie(String libelle) {
        String propre = libelle.trim();
        if (categories.trouverParLibelle(propre).isPresent()) {
            throw new MetierException("La catégorie « " + propre + " » existe déjà.");
        }
        return CategorieReponse.de(categories.save(new Categorie(propre)));
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public CategorieReponse renommerCategorie(Long id, String libelle) {
        Categorie c = categories.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Catégorie", id));
        String propre = libelle.trim();
        categories.trouverParLibelle(propre).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new MetierException("La catégorie « " + propre + " » existe déjà.");
        });
        c.setLibelle(propre);
        return CategorieReponse.de(c);
    }

    // ------------------------------------------------------------------- articles

    @Transactional(readOnly = true)
    public PageReponse<ArticleReponse> rechercher(String q, Long categorieId, Boolean actif, String etat,
            Pageable pageable) {
        String filtreEtat = etat == null || etat.isBlank() ? "TOUS" : etat.toUpperCase();
        String texte = q == null || q.isBlank() ? "" : q.trim();
        return PageReponse.de(articles.rechercher(texte, categorieId, actif, filtreEtat, pageable), ArticleReponse::de);
    }

    @Transactional(readOnly = true)
    public ArticleReponse lire(Long id) {
        return ArticleReponse.de(charger(id));
    }

    @Transactional(readOnly = true)
    public StatistiquesReponse statistiques() {
        ArticleRepository.StatistiquesStock s = articles.statistiques();
        return new StatistiquesReponse(s.getArticlesActifs(), s.getStockBas(), s.getRuptures(), s.getValeurStockHt());
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public ArticleReponse creer(CreationArticle d) {
        verifierReferenceLibre(d.reference(), null);
        Article a = new Article();
        a.setReference(d.reference().trim());
        a.setDesignation(d.designation().trim());
        a.setCategorie(categorie(d.categorieId()));
        a.setPrixHt(d.prixHt());
        a.setSeuilAlerte(d.seuilAlerte());
        a.setQuantiteStock(0);
        articles.saveAndFlush(a);
        if (d.quantiteInitiale() > 0) {
            stock.entree(a.getId(), d.quantiteInitiale(), null, "Stock initial");
        }
        journal.tracer("ARTICLE_CREE", "article", a.getId(), a.getReference() + " prix HT " + a.getPrixHt());
        return ArticleReponse.de(charger(a.getId()));
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public ArticleReponse modifier(Long id, ModificationArticle d) {
        Article a = charger(id);
        if (a.getVersion() != d.version()) {
            throw new OptimisticLockingFailureException("Article modifié sur un autre poste");
        }
        verifierReferenceLibre(d.reference(), id);
        if (a.getPrixHt() != d.prixHt()) {
            journal.tracer("PRIX_MODIFIE", "article", id, a.getReference() + " : "
                    + Montants.formater(a.getPrixHt()) + " -> " + Montants.formater(d.prixHt()) + " FCFA HT");
        }
        a.setReference(d.reference().trim());
        a.setDesignation(d.designation().trim());
        a.setCategorie(categorie(d.categorieId()));
        a.setPrixHt(d.prixHt());
        a.setSeuilAlerte(d.seuilAlerte());
        a.setActif(d.actif());
        a.setModifieLe(horloge.instant());
        articles.flush();
        return ArticleReponse.de(a);
    }

    /** Un article déjà vendu ne peut pas être supprimé : il est désactivé (historique conservé). */
    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public void desactiver(Long id) {
        Article a = charger(id);
        a.setActif(false);
        a.setModifieLe(horloge.instant());
        journal.tracer("ARTICLE_DESACTIVE", "article", id, a.getReference());
    }

    Article charger(Long id) {
        return articles.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Article", id));
    }

    private Categorie categorie(Long id) {
        return id == null ? null
                : categories.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Catégorie", id));
    }

    private void verifierReferenceLibre(String reference, Long idActuel) {
        articles.trouverParReference(reference.trim())
                .filter(autre -> !autre.getId().equals(idActuel))
                .ifPresent(autre -> {
                    throw new MetierException("La référence « " + reference.trim() + " » est déjà utilisée par "
                            + autre.getDesignation() + ".");
                });
    }
}
