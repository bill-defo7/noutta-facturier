package cm.noutta.facturier.bureau;

import java.awt.AWTException;
import java.awt.GraphicsEnvironment;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import cm.noutta.facturier.BackendApplication;
import cm.noutta.facturier.sauvegarde.SauvegardeService;

/**
 * Point d'entrée de la version bureau (installeur Windows « NOUTTA Facturier »).
 *
 * Double-clic : PostgreSQL embarqué → application → fenêtre Edge en mode application.
 * Fermeture de la fenêtre : sauvegarde → arrêt de l'application → arrêt de PostgreSQL.
 * Rien ne tourne quand l'application est fermée.
 *
 * Argument --restaurer : outil de restauration d'une sauvegarde (raccourci du menu Démarrer).
 */
public final class Lanceur {

    private static final int PORT_BASE_PREFERE = 54329;
    private static final int PORT_APPLI_PREFERE = 18080;
    private static final Duration DELAI_OUVERTURE_FENETRE = Duration.ofSeconds(45);

    private final DossiersBureau dossiers;
    private final FenetreAttente attente = new FenetreAttente();
    private final AtomicBoolean arretEnCours = new AtomicBoolean();
    private final CountDownLatch quitter = new CountDownLatch(1);
    private InstanceUnique instance;
    private PostgresEmbarque postgres;
    private ConfigurableApplicationContext contexte;
    private Navigateur navigateur;
    private TrayIcon icone;
    private String url;
    private final boolean autoTest;

    private Lanceur(DossiersBureau dossiers, boolean autoTest) {
        this.dossiers = dossiers;
        this.autoTest = autoTest;
    }

    public static void main(String[] args) {
        // --dossier=... : autre emplacement des données (tests). --auto-test : vérification automatique (CI).
        for (String a : args) {
            if (a.startsWith("--dossier=")) {
                System.setProperty("noutta.dossier", a.substring("--dossier=".length()));
            }
        }
        boolean autoTest = Arrays.asList(args).contains("--auto-test");
        FenetreAttente.silencieux = autoTest;
        DossiersBureau dossiers = DossiersBureau.detecter();
        try {
            dossiers.creer();
        } catch (IOException e) {
            FenetreAttente.preparerApparence();
            FenetreAttente.erreur("Impossible de créer le dossier " + dossiers.racine() + ".\n" + e.getMessage());
            System.exit(1);
        }
        Journal.initialiser(dossiers.logs());
        Journal.info("=== NOUTTA Facturier (bureau) - Java " + Runtime.version() + " - dossier " + dossiers.racine());
        FenetreAttente.preparerApparence();

        if (Arrays.asList(args).contains("--restaurer")) {
            java.nio.file.Path fichier = Arrays.stream(args).filter(a -> a.startsWith("--fichier="))
                    .map(a -> java.nio.file.Path.of(a.substring("--fichier=".length()))).findFirst().orElse(null);
            System.exit(Restauration.executer(dossiers, fichier));
        }
        new Lanceur(dossiers, autoTest).demarrer();
    }

    // ================================================================ démarrage

    private void demarrer() {
        try {
            instance = InstanceUnique.acquerir(dossiers.donnees());
            if (instance == null && !rejoindreInstanceEnCours()) {
                attente.fermer();
                System.exit(0);
            }
            attente.afficher("Démarrage en cours, patientez quelques secondes…");
            if (!dossiers.postgresPresent()) {
                throw new IllegalStateException("PostgreSQL embarqué introuvable dans " + dossiers.pgsql()
                        + ". Réinstallez NOUTTA Facturier.");
            }
            DossiersBureau.Secrets secrets = dossiers.secrets();
            postgres = new PostgresEmbarque(dossiers, secrets.motDePasseBase());
            if (!postgres.estInitialisee()) {
                attente.afficher("Premier lancement : préparation de la base de données…");
                postgres.initialiser();
            }
            postgres.demarrer(portLibre(PORT_BASE_PREFERE));
            postgres.creerBaseSiAbsente();
            Runtime.getRuntime().addShutdownHook(new Thread(this::arretSysteme, "noutta-arret"));

            attente.afficher("Ouverture de l'application…");
            int portAppli = portLibre(PORT_APPLI_PREFERE);
            configurerSpring(secrets, portAppli);
            Instant debut = Instant.now();
            contexte = new SpringApplicationBuilder(BackendApplication.class)
                    .profiles("bureau")
                    .headless(false)
                    .registerShutdownHook(false)
                    .run();
            Journal.info("Application prête en " + Duration.between(debut, Instant.now()).toSeconds() + " s");
            url = "http://127.0.0.1:" + portAppli + "/";

            if (autoTest) {
                verifierAutomatiquement();
                return;
            }
            navigateur = new Navigateur(dossiers.profilNavigateur());
            instance.ecouter(this::demandeOuverture);
            installerIcone();
            navigateur.ouvrir(url);
            attendreOuvertureFenetre();
            attente.fermer();
            surveiller();
        } catch (Throwable t) {
            Journal.erreur("Démarrage impossible", t);
            attente.fermer();
            FenetreAttente.erreur("NOUTTA Facturier n'a pas pu démarrer.\n\n" + messageLisible(t)
                    + "\n\nDétail technique : " + Journal.fichier());
            arreterTout(false);
            System.exit(1);
        }
        arreterTout(true);
        System.exit(0);
    }

    /** --auto-test : tout vérifier, fermer normalement, puis contrôler que la sauvegarde existe. */
    private void verifierAutomatiquement() throws Exception {
        Instant debut = Instant.now();
        AutoTest.executer(url);
        verifierFenetre();
        attente.fermer();
        arreterTout(true);
        boolean sauvegarde;
        try (var fichiers = java.nio.file.Files.list(dossiers.sauvegardes())) {
            sauvegarde = fichiers.anyMatch(f -> f.toString().endsWith(".dump")
                    && f.toFile().lastModified() >= debut.toEpochMilli() - 2000);
        }
        if (!sauvegarde) {
            Journal.info("AUTO-TEST ECHEC : aucune sauvegarde créée à la fermeture");
            System.exit(3);
        }
        Journal.info("AUTO-TEST REUSSI");
        System.exit(0);
    }

    /** --auto-test : la fenêtre s'ouvre et sa fermeture est bien détectée (Edge sur Windows). */
    private void verifierFenetre() throws Exception {
        navigateur = new Navigateur(dossiers.profilNavigateur());
        if (!navigateur.suivi()) {
            Journal.info("AUTO-TEST : aucun navigateur Edge/Chrome, fenêtre non vérifiée");
            return;
        }
        navigateur.ouvrir(url);
        Instant limite = Instant.now().plus(Duration.ofSeconds(90));
        while (!navigateur.profilVerrouille() && Instant.now().isBefore(limite)) {
            Thread.sleep(500);
        }
        if (!navigateur.profilVerrouille()) {
            throw new IllegalStateException("AUTO-TEST : ouverture de la fenêtre non détectée (verrou du profil)");
        }
        Journal.info("AUTO-TEST OK : fenêtre ouverte détectée");
        navigateur.fermer();
        limite = Instant.now().plus(Duration.ofSeconds(60));
        while (navigateur.ouvert() && Instant.now().isBefore(limite)) {
            Thread.sleep(500);
        }
        if (navigateur.ouvert()) {
            throw new IllegalStateException("AUTO-TEST : fermeture de la fenêtre non détectée");
        }
        Journal.info("AUTO-TEST OK : fermeture de la fenêtre détectée");
    }

    /**
     * Une instance tourne déjà : lui demander d'afficher sa fenêtre. Si elle est en train de se fermer,
     * attendre qu'elle ait fini puis démarrer normalement.
     */
    private boolean rejoindreInstanceEnCours() throws IOException, InterruptedException {
        String reponse = InstanceUnique.envoyer(dossiers.donnees(), InstanceUnique.OUVRIR);
        if (InstanceUnique.OK.equals(reponse)) {
            Journal.info("Application déjà ouverte : fenêtre réaffichée");
            return false;
        }
        attente.afficher("Fermeture précédente en cours, patientez…");
        Instant limite = Instant.now().plus(Duration.ofMinutes(3));
        while (Instant.now().isBefore(limite)) {
            instance = InstanceUnique.acquerir(dossiers.donnees());
            if (instance != null) {
                return true;
            }
            Thread.sleep(500);
        }
        attente.fermer();
        FenetreAttente.erreur("NOUTTA Facturier est déjà en cours d'utilisation et ne répond pas.\n"
                + "Redémarrez l'ordinateur puis réessayez.");
        return false;
    }

    private void configurerSpring(DossiersBureau.Secrets secrets, int portAppli) {
        // Propriétés système : priorité sur application.yml et sur d'éventuelles variables d'environnement.
        System.setProperty("server.port", String.valueOf(portAppli));
        System.setProperty("spring.datasource.url", postgres.urlJdbc());
        System.setProperty("spring.datasource.username", PostgresEmbarque.UTILISATEUR);
        System.setProperty("spring.datasource.password", secrets.motDePasseBase());
        System.setProperty("app.jwt.secret", secrets.cleJwt());
        System.setProperty("app.sauvegarde.dossier", dossiers.sauvegardes().toString());
        System.setProperty("app.sauvegarde.pg-dump-chemin", postgres.pgDump().toString());
        System.setProperty("logging.file.name", dossiers.logs().resolve("noutta-facturier.log").toString());
    }

    private String demandeOuverture() {
        if (arretEnCours.get()) {
            return InstanceUnique.EN_ARRET;
        }
        try {
            navigateur.ouvrir(url);
            return InstanceUnique.OK;
        } catch (IOException e) {
            Journal.erreur("Réouverture de la fenêtre impossible", e);
            return InstanceUnique.EN_ARRET;
        }
    }

    private void attendreOuvertureFenetre() throws InterruptedException {
        if (!navigateur.suivi()) {
            return;
        }
        Instant limite = Instant.now().plus(DELAI_OUVERTURE_FENETRE);
        while (!navigateur.ouvert() && Instant.now().isBefore(limite)) {
            Thread.sleep(300);
        }
        // Laisser le temps à la fenêtre d'apparaître avant de retirer « Ouverture de l'application… »
        Thread.sleep(1500);
    }

    /** Attend la fermeture de la fenêtre (ou « Quitter » sur l'icône près de l'horloge). */
    private void surveiller() throws InterruptedException {
        if (!navigateur.suivi() || !navigateur.ouvert()) {
            Journal.info("Fenêtre non suivie : arrêt par l'icône près de l'horloge");
            quitter.await();
            return;
        }
        int fermeturesConsecutives = 0;
        while (!quitter.await(1500, TimeUnit.MILLISECONDS)) {
            fermeturesConsecutives = navigateur.ouvert() ? 0 : fermeturesConsecutives + 1;
            if (fermeturesConsecutives >= 2) {
                Journal.info("Fenêtre fermée par l'utilisateur");
                return;
            }
        }
        navigateur.fermer();
    }

    private void installerIcone() {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
            return;
        }
        PopupMenu menu = new PopupMenu();
        MenuItem ouvrir = new MenuItem("Ouvrir NOUTTA Facturier");
        ouvrir.addActionListener(e -> demandeOuverture());
        MenuItem fermer = new MenuItem("Quitter NOUTTA Facturier");
        fermer.addActionListener(e -> quitter.countDown());
        menu.add(ouvrir);
        menu.addSeparator();
        menu.add(fermer);
        icone = new TrayIcon(FenetreAttente.icone(32), "NOUTTA Facturier", menu);
        icone.setImageAutoSize(true);
        icone.addActionListener(e -> demandeOuverture());
        try {
            SystemTray.getSystemTray().add(icone);
        } catch (AWTException e) {
            icone = null;
        }
    }

    // ==================================================================== arrêt

    /** Fermeture normale : sauvegarde puis arrêt complet. */
    private void arreterTout(boolean sauvegarder) {
        if (!arretEnCours.compareAndSet(false, true)) {
            return;
        }
        if (sauvegarder && contexte != null) {
            attente.afficher("Sauvegarde et fermeture…");
            try {
                contexte.getBean(SauvegardeService.class).sauvegardeAutomatique();
            } catch (Exception e) {
                Journal.erreur("Sauvegarde de fermeture impossible", e);
            }
        }
        fermerApplication();
        attente.fermer();
        if (icone != null) {
            SystemTray.getSystemTray().remove(icone);
        }
        if (instance != null) {
            instance.close();
        }
        Journal.info("NOUTTA Facturier fermé");
    }

    /** Arrêt imposé (Windows s'éteint avec l'application ouverte) : rapide, sans sauvegarde. */
    private void arretSysteme() {
        if (arretEnCours.compareAndSet(false, true)) {
            Journal.info("Arrêt du système : fermeture rapide");
            fermerApplication();
        }
    }

    private void fermerApplication() {
        try {
            if (contexte != null) {
                contexte.close();
            }
        } catch (Exception e) {
            Journal.erreur("Arrêt de l'application", e);
        }
        if (postgres != null) {
            postgres.arreter();
        }
    }

    // =================================================================== outils

    static int portLibre(int prefere) throws IOException {
        for (int port = prefere; port < prefere + 20; port++) {
            try (ServerSocket s = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
                return port;
            } catch (IOException e) {
                // occupé : suivant
            }
        }
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }

    static String messageLisible(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) {
            c = c.getCause();
        }
        String m = c.getMessage() == null ? c.getClass().getSimpleName() : c.getMessage();
        return m.length() > 400 ? m.substring(0, 400) + "…" : m;
    }
}
