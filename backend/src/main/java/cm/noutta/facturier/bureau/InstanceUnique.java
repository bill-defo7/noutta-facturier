package cm.noutta.facturier.bureau;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.function.Supplier;

/**
 * Une seule instance à la fois. Un deuxième double-clic ne relance pas tout : il demande à
 * l'instance en cours (par une connexion locale 127.0.0.1) de réafficher la fenêtre.
 * Le verrou est libéré automatiquement par le système si le programme s'arrête brutalement.
 */
final class InstanceUnique implements Closeable {

    static final String OUVRIR = "OUVRIR";
    static final String OK = "OK";
    static final String EN_ARRET = "EN_ARRET";

    private final Path dossier;
    private final FileChannel canal;
    private final FileLock verrou;
    private ServerSocket serveur;

    private InstanceUnique(Path dossier, FileChannel canal, FileLock verrou) {
        this.dossier = dossier;
        this.canal = canal;
        this.verrou = verrou;
    }

    /** Prend le verrou, ou renvoie null si une autre instance le détient. */
    static InstanceUnique acquerir(Path dossier) throws IOException {
        FileChannel canal = FileChannel.open(dossier.resolve("lanceur.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock verrou = canal.tryLock();
            if (verrou != null) {
                return new InstanceUnique(dossier, canal, verrou);
            }
        } catch (OverlappingFileLockException e) {
            // déjà détenu par ce même processus
        }
        canal.close();
        return null;
    }

    /** Répond aux demandes des instances suivantes. */
    void ecouter(Supplier<String> surOuverture) throws IOException {
        serveur = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
        Files.writeString(dossier.resolve("lanceur.port"), String.valueOf(serveur.getLocalPort()),
                StandardCharsets.UTF_8);
        Thread t = new Thread(() -> {
            while (!serveur.isClosed()) {
                try (Socket s = serveur.accept();
                        BufferedReader in = new BufferedReader(
                                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                        PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8)) {
                    s.setSoTimeout(3000);
                    String demande = in.readLine();
                    out.println(OUVRIR.equals(demande) ? surOuverture.get() : "INCONNU");
                } catch (IOException e) {
                    if (!serveur.isClosed()) {
                        Journal.erreur("Demande d'une autre instance non traitée", e);
                    }
                }
            }
        }, "noutta-instance-unique");
        t.setDaemon(true);
        t.start();
    }

    /** Envoyé par une instance suivante. Renvoie la réponse, ou null si l'instance en cours ne répond pas. */
    static String envoyer(Path dossier, String demande) {
        try {
            int port = Integer.parseInt(Files.readString(dossier.resolve("lanceur.port")).trim());
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 2000);
                s.setSoTimeout(5000);
                PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8);
                out.println(demande);
                return new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                        .readLine();
            }
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void close() {
        try {
            if (serveur != null) {
                serveur.close();
            }
            verrou.release();
            canal.close();
        } catch (IOException e) {
            // libéré de toute façon à la fin du processus
        }
    }
}
