package cm.noutta.facturier.document;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import cm.noutta.facturier.client.Client;
import cm.noutta.facturier.utilisateur.Utilisateur;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Facture, reçu, pro forma ou avoir.
 * Les informations du client et les taux sont copiés dans le document : il reste
 * identique à ce qui a été imprimé, même si la fiche client ou les taux changent.
 */
@Entity
@Table(name = "document")
@Getter
@Setter
@NoArgsConstructor
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private TypeDocument type;

    @Column(name = "numero", length = 30)
    private String numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 12)
    private StatutDocument statut = StatutDocument.BROUILLON;

    @Column(name = "date_document")
    private LocalDate dateDocument;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id")
    private Client client;

    @Column(name = "client_nom", length = 150)
    private String clientNom;

    @Column(name = "client_adresse", length = 250)
    private String clientAdresse;

    @Column(name = "client_niu", length = 40)
    private String clientNiu;

    @Column(name = "objet", length = 200)
    private String objet;

    @Column(name = "taux_tva", nullable = false, precision = 5, scale = 2)
    private BigDecimal tauxTva;

    @Column(name = "taux_acompte_ir", nullable = false, precision = 5, scale = 2)
    private BigDecimal tauxAcompteIr;

    @Column(name = "applique_acompte_ir", nullable = false)
    private boolean appliqueAcompteIr;

    @Column(name = "total_ht", nullable = false)
    private long totalHt;

    @Column(name = "montant_tva", nullable = false)
    private long montantTva;

    @Column(name = "total_ttc", nullable = false)
    private long totalTtc;

    @Column(name = "montant_acompte_ir", nullable = false)
    private long montantAcompteIr;

    @Column(name = "net_a_payer", nullable = false)
    private long netAPayer;

    @Column(name = "montant_paye", nullable = false)
    private long montantPaye;

    /** Somme des nets des avoirs émis sur ce document. */
    @Column(name = "montant_avoirs", nullable = false)
    private long montantAvoirs;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_origine_id")
    private Document documentOrigine;

    @Column(name = "motif", length = 300)
    private String motif;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cree_par", nullable = false)
    private Utilisateur creePar;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "valide_par")
    private Utilisateur validePar;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "valide_le")
    private Instant valideLe;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordre ASC")
    private List<LigneDocument> lignes = new ArrayList<>();

    public void ajouterLigne(LigneDocument ligne) {
        ligne.setDocument(this);
        ligne.setOrdre(lignes.size() + 1);
        lignes.add(ligne);
    }

    public void viderLignes() {
        lignes.clear();
    }

    public boolean estBrouillon() {
        return statut == StatutDocument.BROUILLON;
    }

    /** Reste dû (0 si soldé ; jamais négatif). */
    public long resteAPayer() {
        if (!type.estVente() || statut != StatutDocument.VALIDE) {
            return 0;
        }
        return Math.max(0, netAPayer - montantPaye - montantAvoirs);
    }

    public StatutPaiement statutPaiement() {
        if (!type.estVente() || statut != StatutDocument.VALIDE) {
            return StatutPaiement.SANS_OBJET;
        }
        if (resteAPayer() == 0) {
            return StatutPaiement.PAYE;
        }
        return montantPaye > 0 ? StatutPaiement.PARTIEL : StatutPaiement.NON_PAYE;
    }

    public void appliquerTotaux(CalculateurMontants.Totaux t) {
        this.totalHt = t.totalHt();
        this.montantTva = t.montantTva();
        this.totalTtc = t.totalTtc();
        this.montantAcompteIr = t.montantAcompteIr();
        this.netAPayer = t.netAPayer();
    }
}
