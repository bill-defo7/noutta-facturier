package cm.noutta.facturier.stock;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.stock.StockService.MouvementReponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/stock")
@RequiredArgsConstructor
public class StockController {

    private final StockService service;

    public record DemandeEntree(@NotNull Long articleId, @Positive int quantite,
            @Size(max = 120) String fournisseur, @Size(max = 200) String note) {
    }

    public record DemandeAjustement(@NotNull Long articleId, @PositiveOrZero int quantiteComptee,
            @Size(max = 200) String motif) {
    }

    @PostMapping("/entrees")
    @ResponseStatus(HttpStatus.CREATED)
    public MouvementReponse entree(@Valid @RequestBody DemandeEntree d) {
        return service.entree(d.articleId(), d.quantite(), d.fournisseur(), d.note());
    }

    @PostMapping("/ajustements")
    @ResponseStatus(HttpStatus.CREATED)
    public MouvementReponse ajustement(@Valid @RequestBody DemandeAjustement d) {
        return service.ajustement(d.articleId(), d.quantiteComptee(), d.motif());
    }

    @GetMapping("/mouvements")
    public PageReponse<MouvementReponse> mouvements(
            @RequestParam(required = false) Long articleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return service.historique(articleId, PageRequest.of(page, Math.min(taille, 200)));
    }
}
