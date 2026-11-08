package cm.noutta.facturier.utilisateur;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class UtilisateurDtos {

    private UtilisateurDtos() {
    }

    public record UtilisateurReponse(Long id, String nom, String login, Role role, boolean actif,
            boolean doitChangerMotDePasse, Instant derniereConnexion) {

        public static UtilisateurReponse de(Utilisateur u) {
            return new UtilisateurReponse(u.getId(), u.getNom(), u.getLogin(), u.getRole(), u.isActif(),
                    u.isDoitChangerMotDePasse(), u.getDerniereConnexion());
        }
    }

    public record CreationUtilisateur(
            @NotBlank @Size(max = 100) String nom,
            @NotBlank @Size(min = 3, max = 50)
            @Pattern(regexp = "[A-Za-z0-9._-]+", message = "lettres, chiffres, point, tiret ou souligné uniquement")
            String login,
            @NotNull Role role,
            @NotBlank @Size(min = 8, max = 72, message = "8 caractères minimum") String motDePasse) {
    }

    public record ModificationUtilisateur(
            @NotBlank @Size(max = 100) String nom,
            @NotNull Role role,
            boolean actif) {
    }

    public record ReinitialisationMotDePasse(
            @NotBlank @Size(min = 8, max = 72, message = "8 caractères minimum") String nouveauMotDePasse) {
    }
}
