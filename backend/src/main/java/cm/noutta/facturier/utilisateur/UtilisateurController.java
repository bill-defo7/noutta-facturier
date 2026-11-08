package cm.noutta.facturier.utilisateur;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import cm.noutta.facturier.utilisateur.UtilisateurDtos.CreationUtilisateur;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.ModificationUtilisateur;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.ReinitialisationMotDePasse;
import cm.noutta.facturier.utilisateur.UtilisateurDtos.UtilisateurReponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/utilisateurs")
@RequiredArgsConstructor
public class UtilisateurController {

    private final UtilisateurService service;

    @GetMapping
    public List<UtilisateurReponse> lister() {
        return service.lister();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UtilisateurReponse creer(@Valid @RequestBody CreationUtilisateur demande) {
        return service.creer(demande);
    }

    @PutMapping("/{id}")
    public UtilisateurReponse modifier(@PathVariable Long id, @Valid @RequestBody ModificationUtilisateur demande) {
        return service.modifier(id, demande);
    }

    @PostMapping("/{id}/reinitialiser-mot-de-passe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reinitialiser(@PathVariable Long id, @Valid @RequestBody ReinitialisationMotDePasse demande) {
        service.reinitialiserMotDePasse(id, demande.nouveauMotDePasse());
    }
}
