package cm.noutta.facturier.bureau;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Journal du lanceur (logs\lanceur.log). Spring Boot n'est pas encore démarré quand le lanceur
 * prépare la base : ce petit journal trace tout ce qui se passe avant et après lui.
 */
final class Journal {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final long TAILLE_MAX = 2L * 1024 * 1024;
    private static Path fichier;

    private Journal() {
    }

    static synchronized void initialiser(Path dossierLogs) {
        fichier = dossierLogs.resolve("lanceur.log");
        try {
            if (Files.exists(fichier) && Files.size(fichier) > TAILLE_MAX) {
                Files.move(fichier, dossierLogs.resolve("lanceur.1.log"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            // journal non critique
        }
    }

    static Path fichier() {
        return fichier;
    }

    static void info(String message) {
        ecrire("INFO ", message, null);
    }

    static void erreur(String message, Throwable t) {
        ecrire("ERREUR", message, t);
    }

    private static synchronized void ecrire(String niveau, String message, Throwable t) {
        StringBuilder ligne = new StringBuilder()
                .append(LocalDateTime.now().format(FORMAT)).append(' ').append(niveau).append(' ').append(message)
                .append(System.lineSeparator());
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            ligne.append(sw);
        }
        if (fichier == null) {
            System.err.print(ligne);
            return;
        }
        try {
            Files.writeString(fichier, ligne, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.print(ligne);
        }
    }
}
