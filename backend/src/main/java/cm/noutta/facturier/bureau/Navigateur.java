package cm.noutta.facturier.bureau;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Fenêtre de l'application : Microsoft Edge (présent sur tout Windows 10/11) en mode « application »,
 * sans barre d'adresse ni onglets, avec un profil séparé du navigateur personnel.
 *
 * Fermeture détectée par le verrou du profil : Edge/Chrome garde le fichier « lockfile » (Windows)
 * ou « SingletonLock » (Linux) tant qu'une fenêtre de ce profil est ouverte. C'est fiable même
 * quand Edge rouvre la fenêtre dans un processus existant.
 */
final class Navigateur {

    private final Path profil;
    private final Optional<Path> executable;
    private Process processus;

    Navigateur(Path profil) {
        this.profil = profil;
        this.executable = trouver();
        Journal.info("Navigateur : " + executable.map(Path::toString).orElse("navigateur par défaut du système"));
    }

    /** La fermeture de la fenêtre peut-elle être détectée ? (faux = navigateur par défaut, non suivi) */
    boolean suivi() {
        return executable.isPresent();
    }

    synchronized void ouvrir(String url) throws IOException {
        if (executable.isEmpty()) {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
            throw new IOException("Aucun navigateur trouvé (Microsoft Edge ou Google Chrome)");
        }
        Files.createDirectories(profil);
        List<String> cmd = new ArrayList<>(List.of(executable.get().toString(),
                "--app=" + url,
                "--user-data-dir=" + profil,
                "--no-first-run",
                "--no-default-browser-check",
                "--disable-sync",
                "--disable-features=Translate,msEdgeTranslate,EdgeCollections,msUndersideButton",
                "--start-maximized"));
        Process p = new ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (processus == null || !processus.isAlive()) {
            processus = p;
        }
    }

    /** Une fenêtre de l'application est-elle encore ouverte ? */
    synchronized boolean ouvert() {
        return (processus != null && processus.isAlive()) || profilVerrouille();
    }

    /** Ferme les fenêtres (choix « Quitter » de l'icône près de l'horloge). */
    synchronized void fermer() {
        if (processus != null && processus.isAlive()) {
            processus.descendants().forEach(ProcessHandle::destroy);
            processus.destroy();
        }
    }

    /** Verrou du profil détecté (Edge/Chrome ouvert sur ce profil), indépendamment du processus suivi. */
    boolean profilVerrouille() {
        if (DossiersBureau.WINDOWS) {
            Path verrou = profil.resolve("lockfile");
            if (!Files.exists(verrou)) {
                return false;
            }
            // Edge l'ouvre sans partage en écriture : l'ouvrir en écriture échoue tant qu'il tourne.
            try (FileChannel c = FileChannel.open(verrou, StandardOpenOption.WRITE)) {
                return false;
            } catch (IOException e) {
                return true;
            }
        }
        Path verrou = profil.resolve("SingletonLock");
        if (!Files.exists(verrou, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        try {
            // Lien symbolique « machine-pid » : vérifier que le processus existe toujours
            String cible = Files.readSymbolicLink(verrou).toString();
            long pid = Long.parseLong(cible.substring(cible.lastIndexOf('-') + 1));
            return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
        } catch (Exception e) {
            return true;
        }
    }

    private static Optional<Path> trouver() {
        String force = System.getProperty("noutta.navigateur");
        if (force != null && !force.isBlank()) {
            return Optional.of(Path.of(force)).filter(Files::isRegularFile);
        }
        List<Path> candidats = new ArrayList<>();
        if (DossiersBureau.WINDOWS) {
            for (String variable : List.of("ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA")) {
                String base = System.getenv(variable);
                if (base != null) {
                    candidats.add(Path.of(base, "Microsoft", "Edge", "Application", "msedge.exe"));
                }
            }
            for (String variable : List.of("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA")) {
                String base = System.getenv(variable);
                if (base != null) {
                    candidats.add(Path.of(base, "Google", "Chrome", "Application", "chrome.exe"));
                }
            }
        } else {
            String chemin = System.getenv().getOrDefault("PATH", "/usr/bin:/usr/local/bin");
            for (String nom : List.of("microsoft-edge", "google-chrome", "google-chrome-stable", "chromium",
                    "chromium-browser")) {
                for (String dossier : chemin.split(java.io.File.pathSeparator)) {
                    candidats.add(Path.of(dossier, nom));
                }
            }
        }
        return candidats.stream().filter(Files::isRegularFile).filter(Files::isExecutable).findFirst();
    }
}
