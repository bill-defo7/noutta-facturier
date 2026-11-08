package cm.noutta.facturier.document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Ligne de document. Référence, désignation et prix sont COPIÉS au moment de la saisie :
 * une ancienne facture reste exacte même si l'article change de prix ou de nom ensuite.
 */
@Entity
@Table(name = "ligne_document")
@Getter
@Setter
@NoArgsConstructor
public class LigneDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "ordre", nullable = false)
    private int ordre;

    /** Article du catalogue (sortie de stock), ou null. */
    @Column(name = "article_id")
    private Long articleId;

    /** Service d'impression / finition, ou null. */
    @Column(name = "tarif_impression_id")
    private Long tarifImpressionId;

    /** Pour un avoir : ligne de la facture d'origine. */
    @Column(name = "ligne_origine_id")
    private Long ligneOrigineId;

    @Column(name = "reference", length = 40)
    private String reference;

    @Column(name = "designation", nullable = false, length = 250)
    private String designation;

    @Column(name = "quantite", nullable = false)
    private int quantite;

    @Column(name = "prix_unitaire_ht", nullable = false)
    private long prixUnitaireHt;

    @Column(name = "montant_ht", nullable = false)
    private long montantHt;

    public void calculerMontant() {
        this.montantHt = Math.multiplyExact((long) quantite, prixUnitaireHt);
    }
}
