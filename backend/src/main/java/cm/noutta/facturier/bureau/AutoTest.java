package cm.noutta.facturier.bureau;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vérification de bout en bout de l'application installée (argument --auto-test).
 * Utilisée par GitHub Actions sur un vrai Windows, avec l'exécutable produit par jpackage :
 * Java réduit, PostgreSQL embarqué, Spring Boot, interface, connexion, vente, PDF, Excel.
 * Ne jamais lancer sur les données d'un client (elle crée une vente) : utiliser --dossier=...
 */
final class AutoTest {

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String base;
    private String jeton;

    private AutoTest(String base) {
        this.base = base;
    }

    static void executer(String url) throws IOException, InterruptedException {
        new AutoTest(url.endsWith("/") ? url.substring(0, url.length() - 1) : url).toutVerifier();
    }

    private void toutVerifier() throws IOException, InterruptedException {
        verifier("Santé", get("/actuator/health", false), 200, "\"UP\"");
        verifier("Interface (index.html)", get("/", false), 200, "<div id=\"root\"");
        verifier("Route de l'interface (/vente)", get("/vente", false), 200, "<div id=\"root\"");

        String connexion = verifier("Connexion du gérant", post("/api/auth/connexion",
                "{\"login\":\"gerant\",\"motDePasse\":\"Noutta@2026\"}"), 200, "\"jeton\"");
        jeton = extraire(connexion, "\"jeton\"\\s*:\\s*\"([^\"]+)\"");

        verifier("Profil connecté", get("/api/auth/moi", true), 200, "gerant");
        verifier("Recherche d'articles", get("/api/articles?page=0&taille=5", true), 200, "\"contenu\"");
        verifier("Recherche de documents", get("/api/documents?page=0&taille=5", true), 200, "\"contenu\"");

        String vente = verifier("Vente au comptoir", post("/api/ventes",
                "{\"document\":{\"type\":\"RECU\",\"lignes\":[{\"articleId\":1,\"quantite\":1}]},"
                        + "\"paiement\":{\"mode\":\"ESPECES\",\"montant\":1000,\"montantRecu\":1000}}"),
                201, "\"numero\"");
        String id = extraire(vente, "\"id\"\\s*:\\s*(\\d+)");

        HttpResponse<byte[]> pdf = binaire("/api/documents/" + id + "/pdf");
        if (pdf.statusCode() != 200 || !new String(pdf.body(), 0, Math.min(5, pdf.body().length),
                StandardCharsets.ISO_8859_1).startsWith("%PDF")) {
            throw new IOException("PDF du reçu : réponse " + pdf.statusCode());
        }
        Journal.info("AUTO-TEST OK : PDF du reçu (" + pdf.body().length + " octets)");

        String aujourdhui = LocalDate.now().toString();
        verifier("Rapport", get("/api/rapports/synthese?du=" + aujourdhui + "&au=" + aujourdhui, true), 200,
                "nombreVentes");
        HttpResponse<byte[]> excel = binaire("/api/documents/export");
        if (excel.statusCode() != 200 || excel.body().length < 100 || excel.body()[0] != 'P') {
            throw new IOException("Export Excel : réponse " + excel.statusCode());
        }
        Journal.info("AUTO-TEST OK : export Excel (" + excel.body().length + " octets)");
    }

    private String verifier(String etape, HttpResponse<String> r, int statut, String contenu) throws IOException {
        if (r.statusCode() != statut || !r.body().contains(contenu)) {
            String extrait = r.body().length() > 300 ? r.body().substring(0, 300) : r.body();
            throw new IOException(etape + " : réponse " + r.statusCode() + " " + extrait);
        }
        Journal.info("AUTO-TEST OK : " + etape);
        return r.body();
    }

    private HttpResponse<String> get(String chemin, boolean authentifie) throws IOException, InterruptedException {
        return http.send(requete(chemin, authentifie).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> post(String chemin, String json) throws IOException, InterruptedException {
        return http.send(requete(chemin, jeton != null)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<byte[]> binaire(String chemin) throws IOException, InterruptedException {
        return http.send(requete(chemin, true).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpRequest.Builder requete(String chemin, boolean authentifie) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + chemin)).timeout(Duration.ofSeconds(60));
        if (authentifie && jeton != null) {
            b.header("Authorization", "Bearer " + jeton);
        }
        return b;
    }

    private static String extraire(String texte, String motif) throws IOException {
        Matcher m = Pattern.compile(motif).matcher(texte);
        if (!m.find()) {
            throw new IOException("Valeur introuvable (" + motif + ") dans : " + texte);
        }
        return m.group(1);
    }
}
