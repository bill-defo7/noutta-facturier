package cm.noutta.facturier.bureau;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DossiersBureauTest {

    @TempDir
    Path temp;

    @AfterEach
    void nettoyer() {
        System.clearProperty("noutta.dossier");
        System.clearProperty("noutta.pgsql");
    }

    private DossiersBureau dossiers() throws IOException {
        System.setProperty("noutta.dossier", temp.resolve("NOUTTA").toString());
        System.setProperty("noutta.pgsql", temp.resolve("pgsql").toString());
        DossiersBureau d = DossiersBureau.detecter();
        d.creer();
        return d;
    }

    @Test
    void creeLesDossiersDeDonnees() throws IOException {
        DossiersBureau d = dossiers();

        assertThat(d.donnees()).isDirectory();
        assertThat(d.sauvegardes()).isDirectory();
        assertThat(d.logs()).isDirectory();
        assertThat(d.pgdata()).isEqualTo(temp.resolve("NOUTTA").resolve("donnees").resolve("postgres"));
        assertThat(d.binaire("pg_ctl").getFileName().toString()).startsWith("pg_ctl");
        assertThat(d.postgresPresent()).isFalse();
    }

    @Test
    void secretsGeneresUneSeuleFoisPuisRelus() throws IOException {
        DossiersBureau d = dossiers();

        DossiersBureau.Secrets premiers = d.secrets();
        DossiersBureau.Secrets relus = d.secrets();

        assertThat(premiers.motDePasseBase()).hasSizeGreaterThanOrEqualTo(24).matches("[A-Za-z0-9]+");
        assertThat(premiers.cleJwt()).hasSizeGreaterThanOrEqualTo(48);
        assertThat(relus).isEqualTo(premiers);
        assertThat(Files.readString(d.donnees().resolve("secrets.properties"))).contains("db.mot-de-passe");
    }

    @Test
    void instanceUnique() throws IOException {
        DossiersBureau d = dossiers();

        try (InstanceUnique premiere = InstanceUnique.acquerir(d.donnees())) {
            assertThat(premiere).isNotNull();
            premiere.ecouter(() -> InstanceUnique.OK);
            assertThat(InstanceUnique.envoyer(d.donnees(), InstanceUnique.OUVRIR)).isEqualTo(InstanceUnique.OK);
        }
        try (InstanceUnique apres = InstanceUnique.acquerir(d.donnees())) {
            assertThat(apres).isNotNull();
        }
    }

    @Test
    void portLibreEviteUnPortOccupe() throws IOException {
        try (ServerSocket occupe = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            int port = Lanceur.portLibre(occupe.getLocalPort());
            assertThat(port).isNotEqualTo(occupe.getLocalPort()).isPositive();
        }
    }

    @Test
    void messageLisibleRemonteALaCause() {
        Exception e = new IllegalStateException("enveloppe", new IOException("pg_ctl a échoué"));
        assertThat(Lanceur.messageLisible(e)).isEqualTo("pg_ctl a échoué");
    }
}
