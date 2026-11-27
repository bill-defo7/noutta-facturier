package cm.noutta.facturier.bureau;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * PostgreSQL embarqué : le lanceur le démarre et l'arrête lui-même, aucun service Windows.
 * N'écoute que sur 127.0.0.1 : la base n'est jamais visible depuis le réseau.
 *
 * Tous les outils sont lancés avec leur sortie redirigée vers un fichier (jamais vers un tube) :
 * sous Windows, postgres.exe hérite des descripteurs de pg_ctl et bloquerait la lecture d'un tube.
 */
final class PostgresEmbarque {

    static final String BASE = "noutta_facturier";
    static final String UTILISATEUR = "noutta";
    private static final Duration DELAI_COURT = Duration.ofMinutes(2);
    private static final Duration DELAI_LONG = Duration.ofMinutes(30);

    private final DossiersBureau dossiers;
    private final String motDePasse;
    private int port = -1;

    PostgresEmbarque(DossiersBureau dossiers, String motDePasse) {
        this.dossiers = dossiers;
        this.motDePasse = motDePasse;
    }

    boolean estInitialisee() {
        return Files.isRegularFile(dossiers.pgdata().resolve("PG_VERSION"));
    }

    /** Première utilisation : crée le cluster (utilisateur noutta, mot de passe chiffré SCRAM). */
    void initialiser() throws IOException {
        Path pgdata = dossiers.pgdata();
        Path fichierMdp = dossiers.donnees().resolve("initdb.tmp");
        Files.writeString(fichierMdp, motDePasse, StandardCharsets.UTF_8);
        try {
            List<String> base = new ArrayList<>(List.of(dossiers.binaire("initdb").toString(),
                    "-D", pgdata.toString(), "-U", UTILISATEUR, "--pwfile=" + fichierMdp,
                    "--auth=scram-sha-256", "--encoding=UTF8", "--locale=C"));
            // Tri alphabétique à la française (accents) grâce à ICU ; repli sur le tri simple si indisponible.
            List<String> avecIcu = new ArrayList<>(base);
            avecIcu.addAll(List.of("--locale-provider=icu", "--icu-locale=fr-FR"));
            Resultat r = executer(avecIcu, DELAI_COURT, false);
            if (r.code() != 0) {
                Journal.info("initdb avec ICU impossible, repli sur le tri simple : " + r.sortie());
                supprimerDossier(pgdata);
                executer(base, DELAI_COURT, true);
            }
        } finally {
            Files.deleteIfExists(fichierMdp);
        }
        Journal.info("Base PostgreSQL initialisée dans " + pgdata);
    }

    void demarrer(int portChoisi) throws IOException {
        nettoyerTemporaires();
        if (estDemarree()) {
            // Reste d'une session interrompue (coupure de courant, arrêt forcé) : on repart proprement.
            Journal.info("PostgreSQL tournait encore : arrêt avant redémarrage");
            arreter();
        }
        this.port = portChoisi;
        executer(List.of(dossiers.binaire("pg_ctl").toString(), "start", "-D", dossiers.pgdata().toString(),
                "-l", dossiers.logs().resolve("postgres.log").toString(), "-w", "-t", "120",
                "-o", "-p " + port + " -c listen_addresses=127.0.0.1 -c max_connections=30"
                        + " -c shared_buffers=64MB"
                        // Sous Windows aucun socket local par défaut ; ailleurs, un dossier accessible en écriture
                        + (DossiersBureau.WINDOWS ? "" : " -c unix_socket_directories=" + dossiers.donnees())),
                DELAI_COURT, true);
        Journal.info("PostgreSQL démarré sur 127.0.0.1:" + port);
    }

    boolean estDemarree() {
        if (!estInitialisee()) {
            return false;
        }
        try {
            return executer(List.of(dossiers.binaire("pg_ctl").toString(), "status", "-D",
                    dossiers.pgdata().toString()), DELAI_COURT, false).code() == 0;
        } catch (IOException e) {
            return false;
        }
    }

    void creerBaseSiAbsente() throws IOException {
        Resultat r = executer(client("psql", "-d", "postgres", "-tAc",
                "SELECT 1 FROM pg_database WHERE datname = '" + BASE + "'"), DELAI_COURT, true);
        if (!r.sortie().trim().startsWith("1")) {
            executer(client("createdb", "-T", "template0", "-E", "UTF8", BASE), DELAI_COURT, true);
            Journal.info("Base " + BASE + " créée");
        }
    }

    /** La base contient-elle déjà les tables de l'application ? */
    boolean contientDesDonnees() throws IOException {
        Resultat r = executer(client("psql", "-d", BASE, "-tAc",
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'"), DELAI_COURT, true);
        return !r.sortie().trim().startsWith("0");
    }

    void sauvegarder(Path fichier) throws IOException {
        executer(client("pg_dump", "--format=custom", "--no-owner", "--no-privileges",
                "--file=" + fichier, BASE), DELAI_LONG, true);
    }

    /** Remplace tout le contenu de la base par celui de la sauvegarde, en une seule transaction. */
    void restaurer(Path fichier) throws IOException {
        executer(client("pg_restore", "-d", BASE, "--clean", "--if-exists", "--no-owner", "--no-privileges",
                "--single-transaction", "--exit-on-error", fichier.toString()), DELAI_LONG, true);
    }

    void arreter() {
        if (!estInitialisee()) {
            return;
        }
        try {
            Resultat r = executer(List.of(dossiers.binaire("pg_ctl").toString(), "stop", "-D",
                    dossiers.pgdata().toString(), "-m", "fast", "-w", "-t", "60"), DELAI_COURT, false);
            Journal.info(r.code() == 0 ? "PostgreSQL arrêté" : "Arrêt PostgreSQL : " + r.sortie().trim());
        } catch (IOException e) {
            Journal.erreur("Arrêt PostgreSQL impossible", e);
        }
    }

    int port() {
        return port;
    }

    String urlJdbc() {
        return "jdbc:postgresql://127.0.0.1:" + port + "/" + BASE;
    }

    Path pgDump() {
        return dossiers.binaire("pg_dump");
    }

    // ------------------------------------------------------------------ outils

    private List<String> client(String outil, String... arguments) {
        List<String> cmd = new ArrayList<>(List.of(dossiers.binaire(outil).toString(),
                "-h", "127.0.0.1", "-p", String.valueOf(port), "-U", UTILISATEUR, "-w"));
        cmd.addAll(List.of(arguments));
        return cmd;
    }

    record Resultat(int code, String sortie) {
    }

    private Resultat executer(List<String> commande, Duration delai, boolean exigerSucces) throws IOException {
        Path sortie = Files.createTempFile(dossiers.logs(), "pg-", ".tmp");
        try {
            ProcessBuilder pb = new ProcessBuilder(commande)
                    .redirectErrorStream(true)
                    .redirectOutput(sortie.toFile());
            Map<String, String> env = pb.environment();
            env.keySet().removeIf(k -> k.toUpperCase().startsWith("PG"));
            env.put("PGPASSWORD", motDePasse);
            env.put("PGCLIENTENCODING", "UTF8");
            env.put("PGCONNECT_TIMEOUT", "10");
            Process p = pb.start();
            boolean fini;
            try {
                fini = p.waitFor(delai.toSeconds(), TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
                throw new IOException("Opération interrompue : " + nom(commande));
            }
            if (!fini) {
                p.destroyForcibly();
                throw new IOException(nom(commande) + " ne répond pas (délai dépassé)");
            }
            String texte = lire(sortie);
            tracer(commande, p.exitValue(), texte);
            if (exigerSucces && p.exitValue() != 0) {
                throw new IOException(nom(commande) + " a échoué (code " + p.exitValue() + ") : " + texte.trim());
            }
            return new Resultat(p.exitValue(), texte);
        } finally {
            supprimerSiPossible(sortie);
        }
    }

    /**
     * Sous Windows, postgres.exe (lancé par pg_ctl start) hérite du fichier de sortie et le garde ouvert
     * tant qu'il tourne : la suppression échoue alors. Sans gravité, il est supprimé au lancement suivant.
     */
    private static void supprimerSiPossible(Path fichier) {
        try {
            Files.deleteIfExists(fichier);
        } catch (IOException e) {
            // encore ouvert par PostgreSQL
        }
    }

    /** Supprime les fichiers temporaires laissés par les lancements précédents. */
    private void nettoyerTemporaires() {
        try (var fichiers = Files.list(dossiers.logs())) {
            fichiers.filter(f -> f.getFileName().toString().startsWith("pg-") && f.toString().endsWith(".tmp"))
                    .forEach(PostgresEmbarque::supprimerSiPossible);
        } catch (IOException e) {
            // non critique
        }
    }

    private void tracer(List<String> commande, int code, String texte) {
        try {
            Files.writeString(dossiers.logs().resolve("postgres-outils.log"),
                    java.time.LocalDateTime.now() + " " + nom(commande) + " " + commande.subList(1, commande.size())
                            + " -> " + code + System.lineSeparator() + texte,
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // journal non critique
        }
    }

    private static String lire(Path fichier) throws IOException {
        byte[] octets = Files.readAllBytes(fichier);
        String utf8 = new String(octets, StandardCharsets.UTF_8);
        // Messages des outils Windows parfois dans la page de code de la console
        return utf8.indexOf('�') >= 0 ? new String(octets, Charset.defaultCharset()) : utf8;
    }

    private static String nom(List<String> commande) {
        return Path.of(commande.get(0)).getFileName().toString().replace(".exe", "");
    }

    private static void supprimerDossier(Path dossier) throws IOException {
        if (!Files.exists(dossier)) {
            return;
        }
        try (var fichiers = Files.walk(dossier)) {
            for (Path p : fichiers.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
