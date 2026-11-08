package cm.noutta.facturier.stock;

import java.time.Instant;

import cm.noutta.facturier.catalogue.Article;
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

/** Historique de stock : une ligne par mouvement, jamais modifiée ni supprimée. */
@Entity
@Table(name = "mouvement_stock")
@Getter
@Setter
@NoArgsConstructor
public class MouvementStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    private Article article;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private TypeMouvement type;

    /** Positif pour une entrée, négatif pour une sortie. */
    @Column(name = "quantite", nullable = false)
    private int quantite;

    @Column(name = "stock_apres", nullable = false)
    private int stockApres;

    @Column(name = "motif", length = 200)
    private String motif;

    @Column(name = "fournisseur", length = 120)
    private String fournisseur;

    @Column(name = "document_id")
    private Long documentId;

    @Column(name = "utilisateur_id", nullable = false)
    private Long utilisateurId;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();
}
