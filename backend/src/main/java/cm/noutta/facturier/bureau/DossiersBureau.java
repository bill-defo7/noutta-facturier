package cm.noutta.facturier.bureau;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Properties;

/**
 * Emplacements utilisés par la version bureau (un seul PC, sans serveur).
 *
 * <pre>
 * C:\NOUTTA\
 * ├── donnees\
 * │   ├── postgres\          base PostgreSQL (ne jamais modifier à la main)
 * │   ├── navigateur\        profil de la fenêtre de l'application
 * │   ├── cache\             cache de démarrage Java
 * │   └── secrets.properties mot de passe de la base, clé de connexion (générés au 1er lancement)
 * ├── sauvegardes\           une sauvegarde à chaque fermeture (copier régulièrement sur clé USB)
 * └── logs\                  journaux
 * </pre>
 *
 * Programme (lecture seule) : dossier d'installation, avec PostgreSQL embarqué dans app\pgsql.
 * Surcharges possibles (tests, autre disque) : -Dnoutta.dossier=... et -Dnoutta.pgsql=...
 */
final class DossiersBureau {

    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    private final Path racine;
    private final Path pgsql;

    private DossiersBureau(Path racine, Path pgsql) {
        this.racine = racine;
        this.pgsql = pgsql;
    }

    static DossiersBureau detecter() {
        String dossier = System.getProperty("noutta.dossier");
        Path racine = dossier != null && !dossier.isBlank() ? Path.of(dossier)
                : WINDOWS ? Path.of("C:\\NOUTTA")
                : Path.of(System.getProperty("user.home"), "noutta");
        String pg = System.getProperty("noutta.pgsql");
        Path pgsql = pg != null && !pg.isBlank() ? Path.of(pg) : dossierProgramme().resolve("pgsql");
        return new DossiersBureau(racine.toAbsolutePath(), pgsql.toAbsolutePath());
    }

    /** Dossier « app » de l'installation jpackage (Windows : &lt;install&gt;\app, Linux : &lt;install&gt;/lib/app). */
    private static Path dossierProgramme() {
        String lanceur = System.getProperty("jpackage.app-path");
        if (lanceur != null) {
            Path installation = Path.of(lanceur).toAbsolutePath().getParent();
            if (Files.isDirectory(installation.resolve("app"))) {
                return installation.resolve("app");
            }
            return installation.getParent().resolve("lib").resolve("app");
        }
        try {
            return Path.of(DossiersBureau.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .getParent();
        } catch (Exception e) {
            return Path.of(".").toAbsolutePath();
        }
    }

    void creer() throws IOException {
        for (Path p : new Path[] { donnees(), cache(), sauvegardes(), logs() }) {
            Files.createDirectories(p);
        }
    }

    Path racine() {
        return racine;
    }

    Path donnees() {
        return racine.resolve("donnees");
    }

    Path pgdata() {
        return donnees().resolve("postgres");
    }

    Path profilNavigateur() {
        return donnees().resolve("navigateur");
    }

    Path cache() {
        return donnees().resolve("cache");
    }

    Path sauvegardes() {
        return racine.resolve("sauvegardes");
    }

    Path logs() {
        return racine.resolve("logs");
    }

    /** Exécutable PostgreSQL embarqué (pg_ctl, initdb, pg_dump...). */
    Path binaire(String nom) {
        return pgsql.resolve("bin").resolve(WINDOWS ? nom + ".exe" : nom);
    }

    boolean postgresPresent() {
        return Files.isRegularFile(binaire("pg_ctl")) && Files.isRegularFile(binaire("initdb"));
    }

    Path pgsql() {
        return pgsql;
    }

    /**
     * Secrets générés une seule fois et conservés avec les données : ils vivent et meurent avec la base.
     */
    Secrets secrets() throws IOException {
        Path fichier = donnees().resolve("secrets.properties");
        Properties p = new Properties();
        if (Files.exists(fichier)) {
            try (Reader r = Files.newBufferedReader(fichier, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        boolean modifie = false;
        if (p.getProperty("db.mot-de-passe", "").isBlank()) {
            p.setProperty("db.mot-de-passe", aleatoire(24));
            modifie = true;
        }
        if (p.getProperty("jwt.secret", "").length() < 48) {
            p.setProperty("jwt.secret", aleatoire(48));
            modifie = true;
        }
        if (modifie) {
            try (Writer w = Files.newBufferedWriter(fichier, StandardCharsets.UTF_8)) {
                p.store(w, "NOUTTA Facturier - genere automatiquement, ne pas modifier ni partager");
            }
        }
        return new Secrets(p.getProperty("db.mot-de-passe"), p.getProperty("jwt.secret"));
    }

    record Secrets(String motDePasseBase, String cleJwt) {
    }

    private static String aleatoire(int octets) {
        byte[] b = new byte[octets];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b).replace('-', 'x').replace('_', 'y');
    }
}
