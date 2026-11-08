package cm.noutta.facturier.document;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    List<Paiement> findByDocumentIdOrderByDatePaiementAsc(Long documentId);
}
