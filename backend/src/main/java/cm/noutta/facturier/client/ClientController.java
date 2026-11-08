package cm.noutta.facturier.client;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import cm.noutta.facturier.client.ClientService.ClientReponse;
import cm.noutta.facturier.client.ClientService.DemandeClient;
import cm.noutta.facturier.commun.PageReponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/clients")
@RequiredArgsConstructor
public class ClientController {

    private final ClientService service;

    @GetMapping
    public PageReponse<ClientReponse> rechercher(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "true") Boolean actif,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return service.rechercher(q, actif, PageRequest.of(page, Math.min(taille, 200)));
    }

    @GetMapping("/{id}")
    public ClientReponse lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClientReponse creer(@Valid @RequestBody DemandeClient d) {
        return service.creer(d);
    }

    @PutMapping("/{id}")
    public ClientReponse modifier(@PathVariable Long id, @Valid @RequestBody DemandeClient d) {
        return service.modifier(id, d);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactiver(@PathVariable Long id) {
        service.desactiver(id);
    }
}
