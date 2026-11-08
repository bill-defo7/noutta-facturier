package cm.noutta.facturier.impression;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tarif d'un service : impression (prix par page selon couleur/format/face)
 * ou finition (reliure, plastification...).
 */
@Entity
@Table(name = "tarif_impression")
@Getter
@Setter
@NoArgsConstructor
public class TarifImpression {

    public enum Categorie { IMPRESSION, FINITION }

    public enum Couleur { NB, COULEUR }

    public enum Format { A5, A4, A3 }

    /** Unité de facturation : PAGE et FEUILLE se multiplient par les pages, DOCUMENT par les exemplaires. */
    public enum Unite { PAGE, FEUILLE, DOCUMENT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "categorie", nullable = false, length = 20)
    private Categorie categorie;

    @Column(name = "libelle", nullable = false, length = 120)
    private String libelle;

    @Enumerated(EnumType.STRING)
    @Column(name = "couleur", length = 10)
    private Couleur couleur;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", length = 5)
    private Format format;

    @Column(name = "recto_verso")
    private Boolean rectoVerso;

    @Column(name = "prix_unitaire", nullable = false)
    private long prixUnitaire;

    @Enumerated(EnumType.STRING)
    @Column(name = "unite", nullable = false, length = 20)
    private Unite unite = Unite.PAGE;

    @Column(name = "ordre", nullable = false)
    private int ordre;

    @Column(name = "actif", nullable = false)
    private boolean actif = true;
}
