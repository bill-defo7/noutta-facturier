package cm.noutta.facturier.document;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    /** Bornes utilisees quand aucune periode n est choisie. */
    LocalDate DATE_MIN = LocalDate.of(2000, 1, 1);
    LocalDate DATE_MAX = LocalDate.of(2999, 12, 31);

    /**
     * Recherche paginée.
     * paiement : TOUS, NON_PAYE, PARTIEL, PAYE (ne concerne que les ventes validées).
     */
    @EntityGraph(attributePaths = {"creePar", "validePar"})
    @Query("""
            select d from Document d
            where (:type is null or d.type = :type)
              and (:statut is null or d.statut = :statut)
              and (:clientId is null or d.client.id = :clientId)
              and d.dateDocument >= :du
              and d.dateDocument <= :au
              and (:q = ''
                   or lower(d.numero) like lower(concat('%', :q, '%'))
                   or lower(d.clientNom) like lower(concat('%', :q, '%')))
              and (:paiement = 'TOUS'
                   or (d.statut = cm.noutta.facturier.document.StatutDocument.VALIDE
                       and d.type in (cm.noutta.facturier.document.TypeDocument.FACTURE,
                                      cm.noutta.facturier.document.TypeDocument.RECU)
                       and ((:paiement = 'PAYE' and d.netAPayer - d.montantPaye - d.montantAvoirs <= 0)
                         or (:paiement = 'PARTIEL' and d.montantPaye > 0 and d.netAPayer - d.montantPaye - d.montantAvoirs > 0)
                         or (:paiement = 'NON_PAYE' and d.montantPaye = 0 and d.netAPayer - d.montantPaye - d.montantAvoirs > 0))))
            """)
    Page<Document> rechercher(@Param("type") TypeDocument type, @Param("statut") StatutDocument statut,
            @Param("clientId") Long clientId, @Param("du") LocalDate du, @Param("au") LocalDate au,
            @Param("q") String q, @Param("paiement") String paiement, Pageable pageable);

    @EntityGraph(attributePaths = {"lignes", "creePar", "validePar"})
    @Query("select d from Document d where d.id = :id")
    Optional<Document> trouverAvecLignes(@Param("id") Long id);

    /** Verrou exclusif : empêche deux postes de valider / payer le même document en même temps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Document d where d.id = :id")
    Optional<Document> verrouiller(@Param("id") Long id);

    List<Document> findByDocumentOrigineIdOrderByIdAsc(Long documentOrigineId);
}
