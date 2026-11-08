package cm.noutta.facturier.client;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "client")
@Getter
@Setter
@NoArgsConstructor
public class Client {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nom", nullable = false, length = 150)
    private String nom;

    @Column(name = "adresse", length = 250)
    private String adresse;

    @Column(name = "niu", length = 40)
    private String niu;

    @Column(name = "telephone", length = 40)
    private String telephone;

    @Column(name = "email", length = 120)
    private String email;

    /** Administrations et grandes entreprises : retiennent l'acompte IR à la source. */
    @Column(name = "retient_acompte_ir", nullable = false)
    private boolean retientAcompteIr;

    @Column(name = "actif", nullable = false)
    private boolean actif = true;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe = Instant.now();
}
