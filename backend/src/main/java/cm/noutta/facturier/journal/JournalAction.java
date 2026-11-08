package cm.noutta.facturier.journal;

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
@Table(name = "journal_action")
@Getter
@Setter
@NoArgsConstructor
public class JournalAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date_action", nullable = false)
    private Instant dateAction = Instant.now();

    @Column(name = "utilisateur_id")
    private Long utilisateurId;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    @Column(name = "entite", length = 40)
    private String entite;

    @Column(name = "entite_id")
    private Long entiteId;

    @Column(name = "details", length = 1000)
    private String details;
}
