package cm.noutta.facturier.parametres;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Paramètres de l'entreprise : une seule ligne (id = 1). */
@Entity
@Table(name = "parametres")
@Getter
@Setter
@NoArgsConstructor
public class Parametres {

    public static final short ID_UNIQUE = 1;

    @Id
    private Short id;

    @Column(name = "raison_sociale", nullable = false, length = 150)
    private String raisonSociale;

    @Column(name = "activites", length = 1000)
    private String activites;

    @Column(name = "rc", length = 60)
    private String rc;

    @Column(name = "niu", length = 40)
    private String niu;

    @Column(name = "boite_postale", length = 80)
    private String boitePostale;

    @Column(name = "ville", nullable = false, length = 80)
    private String ville;

    @Column(name = "email", length = 120)
    private String email;

    @Column(name = "telephone1", length = 40)
    private String telephone1;

    @Column(name = "telephone2", length = 40)
    private String telephone2;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "logo", columnDefinition = "bytea")
    private byte[] logo;

    @Column(name = "logo_type", length = 60)
    private String logoType;

    @Column(name = "tva_active", nullable = false)
    private boolean tvaActive;

    @Column(name = "taux_tva", nullable = false, precision = 5, scale = 2)
    private BigDecimal tauxTva;

    @Column(name = "taux_acompte_ir", nullable = false, precision = 5, scale = 2)
    private BigDecimal tauxAcompteIr;

    @Column(name = "prefixe_facture", nullable = false, length = 10)
    private String prefixeFacture;

    @Column(name = "prefixe_recu", nullable = false, length = 10)
    private String prefixeRecu;

    @Column(name = "prefixe_proforma", nullable = false, length = 10)
    private String prefixeProforma;

    @Column(name = "prefixe_avoir", nullable = false, length = 10)
    private String prefixeAvoir;

    /** "TTC" ou "NET" : montant écrit en lettres sur la facture. */
    @Column(name = "montant_lettres_base", nullable = false, length = 10)
    private String montantLettresBase;

    @Column(name = "objet_par_defaut", length = 200)
    private String objetParDefaut;

    @Column(name = "mention_bas_page", length = 300)
    private String mentionBasPage;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    /** Taux de TVA effectivement appliqué (0 si la TVA est désactivée). */
    public BigDecimal tauxTvaEffectif() {
        return tvaActive ? tauxTva : BigDecimal.ZERO;
    }
}
