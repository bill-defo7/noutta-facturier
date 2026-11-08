package cm.noutta.facturier.impression;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import cm.noutta.facturier.impression.ImpressionDtos.DemandeCalcul;
import cm.noutta.facturier.impression.ImpressionDtos.DemandeTarif;
import cm.noutta.facturier.impression.ImpressionDtos.ResultatCalcul;
import cm.noutta.facturier.impression.ImpressionDtos.TarifReponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/impression")
@RequiredArgsConstructor
public class ImpressionController {

    private final ImpressionService service;

    @GetMapping("/tarifs")
    public List<TarifReponse> tarifs() {
        return service.tarifs();
    }

    @PostMapping("/tarifs")
    @ResponseStatus(HttpStatus.CREATED)
    public TarifReponse creer(@Valid @RequestBody DemandeTarif d) {
        return service.creer(d);
    }

    @PutMapping("/tarifs/{id}")
    public TarifReponse modifier(@PathVariable Long id, @Valid @RequestBody DemandeTarif d) {
        return service.modifier(id, d);
    }

    @DeleteMapping("/tarifs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        service.supprimer(id);
    }

    @PostMapping("/calcul")
    public ResultatCalcul calculer(@Valid @RequestBody DemandeCalcul d) {
        return service.calculer(d);
    }
}
