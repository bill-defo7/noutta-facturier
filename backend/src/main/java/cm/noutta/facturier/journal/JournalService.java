package cm.noutta.facturier.journal;

import java.time.Instant;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.utilisateur.UtilisateurCourant;
import lombok.RequiredArgsConstructor;

/**
 * Trace les actions sensibles (validation, avoir, changement de prix ou de paramètres...).
 * Écrit dans la transaction de l'action : si l'action échoue, rien n'est tracé.
 */
@Service
@RequiredArgsConstructor
public class JournalService {

    private final JournalActionRepository repository;
    private final UtilisateurCourant utilisateurCourant;

    public void tracer(String action, String entite, Long entiteId, String details) {
        JournalAction ligne = new JournalAction();
        ligne.setUtilisateurId(utilisateurCourant.idOuNull());
        ligne.setAction(action);
        ligne.setEntite(entite);
        ligne.setEntiteId(entiteId);
        ligne.setDetails(details == null || details.length() <= 1000 ? details : details.substring(0, 1000));
        repository.save(ligne);
    }

    public record LigneJournal(Long id, Instant date, Long utilisateurId, String action, String entite,
            Long entiteId, String details) {
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional(readOnly = true)
    public PageReponse<LigneJournal> lister(Pageable pageable) {
        return PageReponse.de(repository.findAllByOrderByDateActionDesc(pageable),
                j -> new LigneJournal(j.getId(), j.getDateAction(), j.getUtilisateurId(), j.getAction(),
                        j.getEntite(), j.getEntiteId(), j.getDetails()));
    }
}
