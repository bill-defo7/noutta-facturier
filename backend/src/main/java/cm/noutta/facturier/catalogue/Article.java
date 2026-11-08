package cm.noutta.facturier.catalogue;

import java.time.Instant;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Article vendu en boutique. La quantité en stock n'est jamais modifiée directement :
 * elle passe toujours par StockService, qui trace chaque mouvement.
 */
@Entity
@Table(name = "article")
@DynamicUpdate // n'écrit que les colonnes modifiées : jamais la quantité par accident
@Getter
@Setter
@NoArgsConstructor
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference", nullable = false, length = 40)
    private String reference;

    @Column(name = "designation", nullable = false, length = 200)
    private String designation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categorie_id")
    private Categorie categorie;

    @Column(name = "prix_ht", nullable = false)
    private long prixHt;

    @Column(name = "quantite_stock", nullable = false)
    private int quantiteStock;

    @Column(name = "seuil_alerte", nullable = false)
    private int seuilAlerte;

    @Column(name = "actif", nullable = false)
    private boolean actif = true;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe = Instant.now();

    public EtatStock etatStock() {
        if (quantiteStock == 0) {
            return EtatStock.RUPTURE;
        }
        return quantiteStock <= seuilAlerte ? EtatStock.STOCK_BAS : EtatStock.DISPONIBLE;
    }
}
