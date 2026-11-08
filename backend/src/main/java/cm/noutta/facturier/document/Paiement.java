package cm.noutta.facturier.document;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "paiement")
@Getter
@Setter
@NoArgsConstructor
public class Paiement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "date_paiement", nullable = false)
    private Instant datePaiement;

    /** Montant imputé sur le document. */
    @Column(name = "montant", nullable = false)
    private long montant;

    /** Espèces : somme remise par le client (pour calculer la monnaie rendue). */
    @Column(name = "montant_recu")
    private Long montantRecu;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private ModePaiement mode;

    /** Numéro de transaction Mobile Money, de chèque ou de virement. */
    @Column(name = "reference", length = 80)
    private String reference;

    @Column(name = "banque", length = 80)
    private String banque;

    @Column(name = "numero_compte", length = 60)
    private String numeroCompte;

    @Column(name = "utilisateur_id", nullable = false)
    private Long utilisateurId;

    public long monnaieRendue() {
        return montantRecu == null ? 0 : montantRecu - montant;
    }
}
