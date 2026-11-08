package cm.noutta.facturier.sauvegarde;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/sauvegardes")
@RequiredArgsConstructor
public class SauvegardeController {

    private final SauvegardeService service;

    @GetMapping
    public SauvegardeService.Etat etat() {
        return service.etat();
    }

    @PostMapping
    public SauvegardeService.Resultat sauvegarder() {
        return service.sauvegarderMaintenant();
    }
}
