package cm.noutta.facturier.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.config.AppProperties;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.utilisateur.Utilisateur;
import cm.noutta.facturier.utilisateur.UtilisateurCourant;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.UtilisateurReponse;
import cm.noutta.facturier.utilisateur.UtilisateurRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String MESSAGE_ECHEC = "Identifiant ou mot de passe incorrect.";

    private final UtilisateurRepository repository;
    private final PasswordEncoder encodeur;
    private final JwtEncoder jwtEncoder;
    private final AppProperties proprietes;
    private final LimiteurTentatives limiteur;
    private final UtilisateurCourant courant;
    private final JournalService journal;
    private final Clock horloge;

    public record Connexion(String jeton, Instant expireLe, UtilisateurReponse utilisateur) {
    }

    @Transactional
    public Connexion connecter(String loginSaisi, String motDePasse) {
        String login = loginSaisi.trim().toLowerCase(Locale.ROOT);
        long blocage = limiteur.minutesDeBlocageRestantes(login);
        if (blocage > 0) {
            throw new LockedException("Trop de tentatives. Réessayez dans " + blocage + " minute(s).");
        }
        Utilisateur u = repository.findByLogin(login).orElse(null);
        if (u == null || !encodeur.matches(motDePasse, u.getMotDePasse())) {
            limiteur.echec(login);
            throw new BadCredentialsException(MESSAGE_ECHEC);
        }
        if (!u.isActif()) {
            throw new BadCredentialsException("Ce compte est désactivé. Contactez le gérant.");
        }
        limiteur.succes(login);
        Instant maintenant = horloge.instant();
        u.setDerniereConnexion(maintenant);
        Instant expiration = maintenant.plus(proprietes.jwt().duree());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("noutta-facturier")
                .subject(String.valueOf(u.getId()))
                .issuedAt(maintenant)
                .expiresAt(expiration)
                .claim("login", u.getLogin())
                .claim("nom", u.getNom())
                .claim("role", u.getRole().name())
                .build();
        JwsHeader entete = JwsHeader.with(MacAlgorithm.HS256).build();
        String jeton = jwtEncoder.encode(JwtEncoderParameters.from(entete, claims)).getTokenValue();
        return new Connexion(jeton, expiration, UtilisateurReponse.de(u));
    }

    @Transactional(readOnly = true)
    public UtilisateurReponse moi() {
        return UtilisateurReponse.de(repository.findById(courant.id()).orElseThrow());
    }

    @Transactional
    public void changerMotDePasse(String ancien, String nouveau) {
        Utilisateur u = repository.findById(courant.id()).orElseThrow();
        if (!encodeur.matches(ancien, u.getMotDePasse())) {
            throw new MetierException("Le mot de passe actuel est incorrect.");
        }
        if (encodeur.matches(nouveau, u.getMotDePasse())) {
            throw new MetierException("Le nouveau mot de passe doit être différent de l'ancien.");
        }
        u.setMotDePasse(encodeur.encode(nouveau));
        u.setDoitChangerMotDePasse(false);
        journal.tracer("MOT_DE_PASSE_CHANGE", "utilisateur", u.getId(), null);
    }
}
