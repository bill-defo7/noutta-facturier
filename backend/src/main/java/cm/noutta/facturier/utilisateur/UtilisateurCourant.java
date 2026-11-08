package cm.noutta.facturier.utilisateur;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Accès à l'utilisateur connecté depuis les services. */
@Component
@RequiredArgsConstructor
public class UtilisateurCourant {

    private final UtilisateurRepository repository;

    public Long id() {
        Long id = idOuNull();
        if (id == null) {
            throw new AccessDeniedException("Utilisateur non authentifié");
        }
        return id;
    }

    /** Null hors requête authentifiée (tâche planifiée, démarrage). */
    public Long idOuNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return Long.valueOf(jwt.getToken().getSubject());
        }
        return null;
    }

    /** Référence légère (sans requête SQL) pour les clés étrangères. */
    public Utilisateur reference() {
        return repository.getReferenceById(id());
    }

    public boolean estGerant() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> ("ROLE_" + Role.GERANT.name()).equals(a.getAuthority()));
    }
}
