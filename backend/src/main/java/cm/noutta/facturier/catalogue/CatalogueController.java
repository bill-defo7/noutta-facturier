package cm.noutta.facturier.catalogue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
import org.springframework.web.multipart.MultipartFile;

import cm.noutta.facturier.catalogue.CatalogueDtos.ArticleReponse;
import cm.noutta.facturier.catalogue.CatalogueDtos.CategorieReponse;
import cm.noutta.facturier.catalogue.CatalogueDtos.CreationArticle;
import cm.noutta.facturier.catalogue.CatalogueDtos.DemandeCategorie;
import cm.noutta.facturier.catalogue.CatalogueDtos.ModificationArticle;
import cm.noutta.facturier.catalogue.CatalogueDtos.RapportImport;
import cm.noutta.facturier.catalogue.CatalogueDtos.StatistiquesReponse;
import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.rapport.ExportExcelService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CatalogueController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final CatalogueService service;
    private final ImportArticlesService importService;
    private final ExportExcelService excel;

    // ------------------------------------------------------------- catégories

    @GetMapping("/categories")
    public List<CategorieReponse> categories() {
        return service.categories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategorieReponse creerCategorie(@Valid @RequestBody DemandeCategorie d) {
        return service.creerCategorie(d.libelle());
    }

    @PutMapping("/categories/{id}")
    public CategorieReponse renommerCategorie(@PathVariable Long id, @Valid @RequestBody DemandeCategorie d) {
        return service.renommerCategorie(id, d.libelle());
    }

    // --------------------------------------------------------------- articles

    /** etat : TOUS, DISPONIBLE, STOCK_BAS, RUPTURE. tri : designation, reference, quantiteStock, prixHt. */
    @GetMapping("/articles")
    public PageReponse<ArticleReponse> rechercher(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categorieId,
            @RequestParam(required = false, defaultValue = "true") Boolean actif,
            @RequestParam(required = false, defaultValue = "TOUS") String etat,
            @RequestParam(defaultValue = "designation") String tri,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        String colonne = List.of("designation", "reference", "quantiteStock", "prixHt").contains(tri) ? tri : "designation";
        return service.rechercher(q, categorieId, actif, etat,
                PageRequest.of(page, Math.min(taille, 500), Sort.by(colonne).and(Sort.by("id"))));
    }

    @GetMapping("/articles/statistiques")
    public StatistiquesReponse statistiques() {
        return service.statistiques();
    }

    @GetMapping("/articles/{id}")
    public ArticleReponse lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PostMapping("/articles")
    @ResponseStatus(HttpStatus.CREATED)
    public ArticleReponse creer(@Valid @RequestBody CreationArticle d) {
        return service.creer(d);
    }

    @PutMapping("/articles/{id}")
    public ArticleReponse modifier(@PathVariable Long id, @Valid @RequestBody ModificationArticle d) {
        return service.modifier(id, d);
    }

    @DeleteMapping("/articles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactiver(@PathVariable Long id) {
        service.desactiver(id);
    }

    @PostMapping(path = "/articles/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RapportImport importer(@RequestParam("fichier") MultipartFile fichier) {
        return importService.importer(fichier);
    }

    @GetMapping("/articles/modele-import")
    public ResponseEntity<byte[]> modeleImport() {
        return excel("modele_import_articles.xlsx", excel.modeleImportArticles());
    }

    @GetMapping("/articles/export")
    public ResponseEntity<byte[]> exporter() {
        return excel("stock.xlsx", excel.stock());
    }

    private static ResponseEntity<byte[]> excel(String nom, byte[] contenu) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nom, StandardCharsets.UTF_8).build().toString())
                .body(contenu);
    }
}
