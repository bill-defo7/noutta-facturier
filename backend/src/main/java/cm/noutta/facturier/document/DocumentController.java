package cm.noutta.facturier.document;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.document.DocumentDtos.DemandeAvoir;
import cm.noutta.facturier.document.DocumentDtos.DemandeDocument;
import cm.noutta.facturier.document.DocumentDtos.DemandePaiement;
import cm.noutta.facturier.document.DocumentDtos.DemandeVente;
import cm.noutta.facturier.document.DocumentDtos.DocumentReponse;
import cm.noutta.facturier.document.DocumentDtos.DocumentResume;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService service;
    private final DocumentPdfService pdf;

    /** Vente au comptoir : crée, valide et encaisse en un seul appel. */
    @PostMapping("/ventes")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentReponse vendre(@Valid @RequestBody DemandeVente demande) {
        return service.vendre(demande);
    }

    @GetMapping("/documents")
    public PageReponse<DocumentResume> rechercher(
            @RequestParam(required = false) TypeDocument type,
            @RequestParam(required = false) StatutDocument statut,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "TOUS") String paiement,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return service.rechercher(type, statut, clientId, du, au, q, paiement,
                PageRequest.of(page, Math.min(taille, 200), Sort.by(Sort.Direction.DESC, "id")));
    }

    @GetMapping("/documents/{id}")
    public DocumentReponse lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PostMapping("/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentReponse creerBrouillon(@Valid @RequestBody DemandeDocument demande) {
        return service.creerBrouillon(demande);
    }

    @PutMapping("/documents/{id}")
    public DocumentReponse modifierBrouillon(@PathVariable Long id, @Valid @RequestBody DemandeDocument demande) {
        return service.modifierBrouillon(id, demande);
    }

    @DeleteMapping("/documents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerBrouillon(@PathVariable Long id) {
        service.supprimerBrouillon(id);
    }

    @PostMapping("/documents/{id}/valider")
    public DocumentReponse valider(@PathVariable Long id) {
        return service.valider(id);
    }

    @PostMapping("/documents/{id}/paiements")
    public DocumentReponse payer(@PathVariable Long id, @Valid @RequestBody DemandePaiement demande) {
        return service.enregistrerPaiement(id, demande);
    }

    @PostMapping("/documents/{id}/avoirs")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentReponse creerAvoir(@PathVariable Long id, @Valid @RequestBody DemandeAvoir demande) {
        return service.creerAvoir(id, demande);
    }

    @PostMapping("/documents/{id}/convertir-en-facture")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentReponse convertir(@PathVariable Long id) {
        return service.convertirProforma(id);
    }

    @PostMapping("/documents/{id}/dupliquer")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentReponse dupliquer(@PathVariable Long id) {
        return service.dupliquer(id);
    }

    /** PDF à afficher dans le navigateur (impression) ; ?telecharger=true pour l'enregistrer. */
    @GetMapping("/documents/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean telecharger) {
        DocumentPdfService.Pdf fichier = pdf.generer(id);
        ContentDisposition disposition = (telecharger ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(fichier.nomFichier(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(fichier.contenu());
    }
}
