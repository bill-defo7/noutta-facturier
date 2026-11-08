package cm.noutta.facturier.utilisateur;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.config.AppProperties;
import lombok.RequiredArgsConstructor;

/**
 * Au tout premier démarrage (aucun utilisateur en base), crée le compte gérant
 * avec le mot de passe initial configuré. Il devra être changé à la première connexion.
 */
@Component
@RequiredArgsConstructor
public class InitialisationGerant implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(InitialisationGerant.class);

    private final UtilisateurRepository repository;
    private final PasswordEncoder encodeur;
    private final AppProperties proprietes;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.Admin admin = proprietes.admin();
        if (repository.count() > 0) {
            if (admin.reinitialiserMotDePasse()) {
                reinitialiser(admin);
            }
            return;
        }
        Utilisateur gerant = new Utilisateur();
        gerant.setNom(admin.nom());
        gerant.setLogin(admin.login().toLowerCase(Locale.ROOT));
        gerant.setRole(Role.GERANT);
        gerant.setMotDePasse(encodeur.encode(admin.motDePasseInitial()));
        gerant.setDoitChangerMotDePasse(true);
        repository.save(gerant);
        LOG.warn("Compte gérant créé : identifiant « {} ». Changez le mot de passe initial dès la première connexion.",
                gerant.getLogin());
    }

    private void reinitialiser(AppProperties.Admin admin) {
        String login = admin.login().toLowerCase(Locale.ROOT);
        repository.findByLogin(login).ifPresentOrElse(u -> {
            u.setMotDePasse(encodeur.encode(admin.motDePasseInitial()));
            u.setRole(Role.GERANT);
            u.setActif(true);
            u.setDoitChangerMotDePasse(true);
            LOG.warn("Mot de passe du compte « {} » réinitialisé. Remettez app.admin.reinitialiser-mot-de-passe à false.",
                    login);
        }, () -> LOG.error("Réinitialisation impossible : aucun compte « {} ».", login));
    }
}
