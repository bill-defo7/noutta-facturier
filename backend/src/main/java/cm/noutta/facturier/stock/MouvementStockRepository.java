package cm.noutta.facturier.stock;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MouvementStockRepository extends JpaRepository<MouvementStock, Long> {

    @EntityGraph(attributePaths = "article")
    @Query("select m from MouvementStock m where (:articleId is null or m.article.id = :articleId) order by m.creeLe desc, m.id desc")
    Page<MouvementStock> rechercher(@Param("articleId") Long articleId, Pageable pageable);
}
