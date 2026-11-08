package cm.noutta.facturier.rapport;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cm.noutta.facturier.document.StatutDocument;
import cm.noutta.facturier.document.TypeDocument;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RapportController {

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RapportService rapports;
    private final ExportExcelService excel;

    @GetMapping("/rapports/synthese")
    public RapportService.Synthese synthese(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return rapports.synthese(du, au);
    }

    @GetMapping("/rapports/par-jour")
    public List<RapportService.PointJour> parJour(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return rapports.chiffreAffairesParJour(du, au);
    }

    @GetMapping("/rapports/meilleurs-articles")
    public List<RapportService.ArticleVendu> meilleursArticles(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(defaultValue = "10") int limite) {
        return rapports.meilleursArticles(du, au, limite);
    }

    @GetMapping("/rapports/par-mode-paiement")
    public List<RapportService.ParMode> parMode(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return rapports.encaissementsParMode(du, au);
    }

    @GetMapping("/rapports/par-vendeur")
    public List<RapportService.ParVendeur> parVendeur(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return rapports.ventesParVendeur(du, au);
    }

    @GetMapping("/rapports/par-activite")
    public List<RapportService.ParActivite> parActivite(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return rapports.ventesParActivite(du, au);
    }

    @GetMapping("/rapports/export")
    public ResponseEntity<byte[]> exportRapport(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return fichierExcel(excel.rapport(du, au), "rapport_" + du + "_" + au + ".xlsx");
    }

    @GetMapping("/documents/export")
    public ResponseEntity<byte[]> exportDocuments(
            @RequestParam(required = false) TypeDocument type,
            @RequestParam(required = false) StatutDocument statut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return fichierExcel(excel.documents(type, statut, du, au), "documents.xlsx");
    }

    static ResponseEntity<byte[]> fichierExcel(byte[] contenu, String nom) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nom, StandardCharsets.UTF_8).build().toString())
                .body(contenu);
    }
}
