package cm.noutta.facturier.utilisateur;

import java.util.List;
import java.util.Locale;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.commun.RessourceIntrouvableException;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.CreationUtilisateur;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.ModificationUtilisateur;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.UtilisateurReponse;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('GERANT')")
public class UtilisateurService {

    private final UtilisateurRepository repository;
    private final PasswordEncoder encodeur;
    private final UtilisateurCourant courant;
    private final JournalService journal;

    @Transactional(readOnly = true)
    public List<UtilisateurReponse> lister() {
        return repository.findAllByOrderByNomAsc().stream().map(UtilisateurReponse::de).toList();
    }

    @Transactional
    public UtilisateurReponse creer(CreationUtilisateur demande) {
        String login = demande.login().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByLogin(login)) {
            throw new MetierException("L'identifiant « " + login + " » est déjà utilisé.");
        }
        Utilisateur u = new Utilisateur();
        u.setNom(demande.nom().trim());
        u.setLogin(login);
        u.setRole(demande.role());
        u.setMotDePasse(encodeur.encode(demande.motDePasse()));
        u.setDoitChangerMotDePasse(true);
        repository.save(u);
        journal.tracer("UTILISATEUR_CREE", "utilisateur", u.getId(), login + " (" + u.getRole() + ")");
        return UtilisateurReponse.de(u);
    }

    @Transactional
    public UtilisateurReponse modifier(Long id, ModificationUtilisateur demande) {
        Utilisateur u = charger(id);
        boolean perdDroitsGerant = u.estGerant() && u.isActif()
                && (demande.role() != Role.GERANT || !demande.actif());
        if (perdDroitsGerant && repository.countByRoleAndActifTrue(Role.GERANT) <= 1) {
            throw new MetierException("Impossible : il doit toujours rester au moins un gérant actif.");
        }
        if (id.equals(courant.id()) && !demande.actif()) {
            throw new MetierException("Vous ne pouvez pas désactiver votre propre compte.");
        }
        u.setNom(demande.nom().trim());
        u.setRole(demande.role());
        u.setActif(demande.actif());
        journal.tracer("UTILISATEUR_MODIFIE", "utilisateur", id,
                u.getLogin() + " rôle=" + u.getRole() + " actif=" + u.isActif());
        return UtilisateurReponse.de(u);
    }

    @Transactional
    public void reinitialiserMotDePasse(Long id, String nouveauMotDePasse) {
        Utilisateur u = charger(id);
        u.setMotDePasse(encodeur.encode(nouveauMotDePasse));
        u.setDoitChangerMotDePasse(true);
        journal.tracer("MOT_DE_PASSE_REINITIALISE", "utilisateur", id, u.getLogin());
    }

    private Utilisateur charger(Long id) {
        return repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Utilisateur", id));
    }
}
