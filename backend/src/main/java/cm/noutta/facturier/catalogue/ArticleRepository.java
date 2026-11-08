package cm.noutta.facturier.catalogue;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArticleRepository extends JpaRepository<Article, Long> {

    @Query("select a from Article a where lower(a.reference) = lower(:reference)")
    Optional<Article> trouverParReference(@Param("reference") String reference);

    /**
     * Recherche paginée. etat : TOUS, DISPONIBLE, STOCK_BAS ou RUPTURE.
     */
    @EntityGraph(attributePaths = "categorie")
    @Query("""
            select a from Article a left join a.categorie c
            where (:actif is null or a.actif = :actif)
              and (:categorieId is null or c.id = :categorieId)
              and (:q = ''
                   or lower(a.designation) like lower(concat('%', :q, '%'))
                   or lower(a.reference) like lower(concat('%', :q, '%')))
              and (:etat = 'TOUS'
                   or (:etat = 'RUPTURE' and a.quantiteStock = 0)
                   or (:etat = 'STOCK_BAS' and a.quantiteStock > 0 and a.quantiteStock <= a.seuilAlerte)
                   or (:etat = 'DISPONIBLE' and a.quantiteStock > a.seuilAlerte))
            """)
    Page<Article> rechercher(@Param("q") String q, @Param("categorieId") Long categorieId,
            @Param("actif") Boolean actif, @Param("etat") String etat, Pageable pageable);

    @EntityGraph(attributePaths = "categorie")
    @Query("select a from Article a where a.actif = true order by a.designation")
    List<Article> tousActifs();

    /**
     * Sortie de stock atomique : ne réussit (1 ligne) que si la quantité est suffisante.
     * Deux postes qui vendent le dernier article en même temps : un seul y parvient.
     */
    @Modifying(flushAutomatically = true)
    @Query("update Article a set a.quantiteStock = a.quantiteStock - :quantite where a.id = :id and a.quantiteStock >= :quantite")
    int retirer(@Param("id") Long id, @Param("quantite") int quantite);

    @Modifying(flushAutomatically = true)
    @Query("update Article a set a.quantiteStock = a.quantiteStock + :quantite where a.id = :id")
    int ajouter(@Param("id") Long id, @Param("quantite") int quantite);

    /** Lecture directe en base (ignore le cache de la session JPA). */
    @Query("select a.quantiteStock from Article a where a.id = :id")
    int quantiteEnBase(@Param("id") Long id);

    interface StatistiquesStock {
        long getArticlesActifs();

        long getStockBas();

        long getRuptures();

        long getValeurStockHt();
    }

    @Query("""
            select count(a) as articlesActifs,
                   coalesce(sum(case when a.quantiteStock > 0 and a.quantiteStock <= a.seuilAlerte then 1 else 0 end), 0) as stockBas,
                   coalesce(sum(case when a.quantiteStock = 0 then 1 else 0 end), 0) as ruptures,
                   coalesce(sum(a.quantiteStock * a.prixHt), 0) as valeurStockHt
            from Article a where a.actif = true
            """)
    StatistiquesStock statistiques();
}
