package cm.noutta.facturier.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import cm.noutta.facturier.utilisateur.UtilisateurDtos.UtilisateurReponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService service;

    public record DemandeConnexion(@NotBlank String login, @NotBlank String motDePasse) {
    }

    public record DemandeChangementMotDePasse(
            @NotBlank String ancienMotDePasse,
            @NotBlank @Size(min = 8, max = 72, message = "8 caractères minimum") String nouveauMotDePasse) {
    }

    @PostMapping("/connexion")
    public AuthService.Connexion connexion(@Valid @RequestBody DemandeConnexion demande) {
        return service.connecter(demande.login(), demande.motDePasse());
    }

    @GetMapping("/moi")
    public UtilisateurReponse moi() {
        return service.moi();
    }

    @PostMapping("/mot-de-passe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changerMotDePasse(@Valid @RequestBody DemandeChangementMotDePasse demande) {
        service.changerMotDePasse(demande.ancienMotDePasse(), demande.nouveauMotDePasse());
    }
}
