package cm.noutta.facturier.document;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LigneDocumentRepository extends JpaRepository<LigneDocument, Long> {

    /** Quantité déjà rendue (par des avoirs validés) pour une ligne de facture. */
    @Query("""
            select coalesce(sum(l.quantite), 0) from LigneDocument l
            where l.ligneOrigineId = :ligneId
              and l.document.statut = cm.noutta.facturier.document.StatutDocument.VALIDE
            """)
    long quantiteDejaRendue(@Param("ligneId") Long ligneId);
}
