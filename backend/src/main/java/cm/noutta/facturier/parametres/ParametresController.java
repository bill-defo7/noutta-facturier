package cm.noutta.facturier.parametres;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import cm.noutta.facturier.document.NumerotationService;
import cm.noutta.facturier.parametres.ParametresDtos.ApercuNumerotation;
import cm.noutta.facturier.parametres.ParametresDtos.ModificationParametres;
import cm.noutta.facturier.parametres.ParametresDtos.ParametresReponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/parametres")
@RequiredArgsConstructor
public class ParametresController {

    private final ParametresService service;
    private final NumerotationService numerotation;

    @GetMapping
    public ParametresReponse lire() {
        return service.lire();
    }

    @PutMapping
    public ParametresReponse modifier(@Valid @RequestBody ModificationParametres demande) {
        return service.modifier(demande);
    }

    @GetMapping("/numerotation")
    public ApercuNumerotation apercuNumerotation() {
        return numerotation.apercu();
    }

    /** Public : utilisable directement dans une balise <img>. */
    @GetMapping("/logo")
    public ResponseEntity<byte[]> logo() {
        ParametresService.Logo logo = service.logo();
        if (logo == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(logo.type()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)))
                .body(logo.contenu());
    }

    @PutMapping(path = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void enregistrerLogo(@RequestParam("fichier") MultipartFile fichier) {
        service.enregistrerLogo(fichier);
    }

    @DeleteMapping("/logo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerLogo() {
        service.supprimerLogo();
    }
}
