package cm.noutta.facturier.utilisateur;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Transforme un jeton valide en utilisateur authentifié.
 * Le rôle et l'état "actif" sont relus en base à chaque requête : un compte désactivé
 * ou un changement de rôle prend effet immédiatement, sans attendre l'expiration du jeton.
 * (Avec 2 ou 3 postes, cette lecture par clé primaire est négligeable.)
 */
@Component
@RequiredArgsConstructor
public class UtilisateurJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UtilisateurRepository repository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Long id = Long.valueOf(jwt.getSubject());
        Utilisateur utilisateur = repository.findById(id)
                .filter(Utilisateur::isActif)
                .orElseThrow(() -> new DisabledException("Compte désactivé ou supprimé. Reconnectez-vous."));
        return new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_" + utilisateur.getRole().name())),
                utilisateur.getLogin());
    }
}
