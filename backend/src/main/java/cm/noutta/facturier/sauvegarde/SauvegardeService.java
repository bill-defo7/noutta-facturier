package cm.noutta.facturier.sauvegarde;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.config.AppProperties;

/**
 * Sauvegarde de la base avec pg_dump (format "custom", compressé, restaurable avec pg_restore).
 *
 * - Automatique chaque jour (app.sauvegarde.cron, 20h par défaut) si app.sauvegarde.active=true ;
 * - à la demande depuis l'écran Paramètres ;
 * - les fichiers plus anciens que app.sauvegarde.conservation-jours sont supprimés.
 *
 * Pensez à copier régulièrement le dossier de sauvegarde hors du PC (clé USB, cloud).
 */
@Service
public class SauvegardeService {

    private static final Logger LOG = LoggerFactory.getLogger(SauvegardeService.class);
    private static final Pattern URL_PG = Pattern.compile("jdbc:postgresql://([^:/]+)(?::(\\d+))?/([^?]+).*");
    private static final DateTimeFormatter HORODATAGE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final String PREFIXE = "noutta_";
    private static final String EXTENSION = ".dump";
    private static final Duration DELAI_MAX = Duration.ofMinutes(15);

    private final AppProperties.Sauvegarde config;
    private final Clock horloge;
    private final String hote;
    private final String port;
    private final String base;
    private final String utilisateur;
    private final String motDePasse;
    private final ReentrantLock verrou = new ReentrantLock();
    private final AtomicReference<Resultat> dernierResultat = new AtomicReference<>();

    public record Resultat(boolean succes, Instant date, String fichier, long tailleOctets, String message) {
    }

    public record FichierSauvegarde(String nom, Instant date, long tailleOctets) {
    }

    public record Etat(boolean automatiqueActive, String planification, String dossier, int conservationJours,
            Resultat derniere, List<FichierSauvegarde> fichiers) {
    }

    public SauvegardeService(AppProperties proprietes, Clock horloge,
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String utilisateur,
            @Value("${spring.datasource.password}") String motDePasse) {
        this.config = proprietes.sauvegarde();
        this.horloge = horloge;
        Matcher m = URL_PG.matcher(url);
        if (m.matches()) {
            this.hote = m.group(1);
            this.port = m.group(2) == null ? "5432" : m.group(2);
            this.base = m.group(3);
        } else {
            this.hote = "localhost";
            this.port = "5432";
            this.base = "noutta_facturier";
            LOG.warn("URL de base non reconnue pour la sauvegarde : {}", url);
        }
        this.utilisateur = utilisateur;
        this.motDePasse = motDePasse;
    }

    @Scheduled(cron = "${app.sauvegarde.cron}", zone = "${app.fuseau-horaire}")
    public void sauvegardeAutomatique() {
        if (config.active()) {
            executer();
        }
    }

    @PreAuthorize("hasRole('GERANT')")
    public Resultat sauvegarderMaintenant() {
        Resultat r = executer();
        if (!r.succes()) {
            throw new MetierException("Échec de la sauvegarde : " + r.message());
        }
        return r;
    }

    @PreAuthorize("hasRole('GERANT')")
    public Etat etat() {
        return new Etat(config.active(), config.cron(), dossier().toAbsolutePath().toString(),
                config.conservationJours(), dernierResultat.get(), lister());
    }

    Resultat executer() {
        if (!verrou.tryLock()) {
            return new Resultat(false, horloge.instant(), null, 0, "Une sauvegarde est déjà en cours.");
        }
        try {
            Path dossier = dossier();
            Files.createDirectories(dossier);
            String nom = PREFIXE + LocalDateTime.now(horloge).format(HORODATAGE) + EXTENSION;
            Path fichier = dossier.resolve(nom);

            ProcessBuilder pb = new ProcessBuilder(config.pgDumpChemin(),
                    "--host=" + hote, "--port=" + port, "--username=" + utilisateur,
                    "--format=custom", "--no-owner", "--no-privileges",
                    "--file=" + fichier.toAbsolutePath(), base);
            pb.environment().put("PGPASSWORD", motDePasse == null ? "" : motDePasse);
            pb.redirectErrorStream(true);
            File journalProcessus = Files.createTempFile("pg_dump", ".log").toFile();
            pb.redirectOutput(journalProcessus);

            Process process = pb.start();
            boolean termine = process.waitFor(DELAI_MAX.toMinutes(), TimeUnit.MINUTES);
            String sortie = Files.readString(journalProcessus.toPath(), StandardCharsets.UTF_8).trim();
            Files.deleteIfExists(journalProcessus.toPath());
            if (!termine) {
                process.destroyForcibly();
                return enregistrer(new Resultat(false, horloge.instant(), null, 0, "pg_dump a dépassé 15 minutes."));
            }
            if (process.exitValue() != 0) {
                Files.deleteIfExists(fichier);
                return enregistrer(new Resultat(false, horloge.instant(), null, 0,
                        "pg_dump a échoué (code " + process.exitValue() + ") : " + sortie));
            }
            purger(dossier);
            long taille = Files.size(fichier);
            LOG.info("Sauvegarde réussie : {} ({} Ko)", fichier, taille / 1024);
            return enregistrer(new Resultat(true, horloge.instant(), nom, taille, "Sauvegarde réussie"));
        } catch (IOException e) {
            return enregistrer(new Resultat(false, horloge.instant(), null, 0,
                    "pg_dump introuvable ou dossier inaccessible (" + e.getMessage()
                            + "). Vérifiez app.sauvegarde.pg-dump-chemin et app.sauvegarde.dossier."));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return enregistrer(new Resultat(false, horloge.instant(), null, 0, "Sauvegarde interrompue."));
        } finally {
            verrou.unlock();
        }
    }

    private Resultat enregistrer(Resultat r) {
        dernierResultat.set(r);
        if (!r.succes()) {
            LOG.error("Sauvegarde en échec : {}", r.message());
        }
        return r;
    }

    private List<FichierSauvegarde> lister() {
        Path dossier = dossier();
        if (!Files.isDirectory(dossier)) {
            return List.of();
        }
        try (Stream<Path> fichiers = Files.list(dossier)) {
            return fichiers
                    .filter(f -> f.getFileName().toString().startsWith(PREFIXE) && f.toString().endsWith(EXTENSION))
                    .map(f -> {
                        try {
                            return new FichierSauvegarde(f.getFileName().toString(),
                                    Files.getLastModifiedTime(f).toInstant(), Files.size(f));
                        } catch (IOException e) {
                            return null;
                        }
                    })
                    .filter(f -> f != null)
                    .sorted(Comparator.comparing(FichierSauvegarde::date).reversed())
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private void purger(Path dossier) {
        if (config.conservationJours() <= 0) {
            return;
        }
        Instant limite = horloge.instant().minus(Duration.ofDays(config.conservationJours()));
        for (FichierSauvegarde f : lister()) {
            if (f.date().isBefore(limite)) {
                try {
                    Files.deleteIfExists(dossier.resolve(f.nom()));
                } catch (IOException e) {
                    LOG.warn("Suppression impossible de l'ancienne sauvegarde {}", f.nom());
                }
            }
        }
    }

    private Path dossier() {
        return Path.of(config.dossier());
    }
}
