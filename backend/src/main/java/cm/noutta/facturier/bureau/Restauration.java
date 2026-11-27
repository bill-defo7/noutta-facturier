package cm.noutta.facturier.bureau;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Outil « Restaurer une sauvegarde » (menu Démarrer > NOUTTA Facturier).
 * Sert aussi à reprendre les données de l'ancienne installation (version serveur).
 *
 * Avant d'écraser quoi que ce soit, une copie de sécurité des données actuelles est faite
 * (sauvegardes\noutta_avant_restauration_*.dump). La restauration est en une seule transaction :
 * en cas d'échec, la base reste exactement comme avant.
 */
final class Restauration {

    private static final DateTimeFormatter HORODATAGE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private Restauration() {
    }

    /**
     * @param fichierImpose fichier à restaurer sans le demander (--fichier=..., vérification automatique) ;
     *                      null = choix par l'utilisateur
     */
    static int executer(DossiersBureau dossiers, Path fichierImpose) {
        boolean interactif = fichierImpose == null;
        if (interactif && GraphicsEnvironment.isHeadless()) {
            Journal.info("Restauration : interface graphique requise");
            return 1;
        }
        FenetreAttente attente = new FenetreAttente();
        PostgresEmbarque postgres = null;
        try (InstanceUnique instance = InstanceUnique.acquerir(dossiers.donnees())) {
            if (instance == null) {
                FenetreAttente.erreur("Fermez d'abord NOUTTA Facturier, puis relancez la restauration.");
                return 1;
            }
            Path fichier = interactif ? choisirFichier(dossiers.sauvegardes()) : fichierImpose;
            if (fichier == null) {
                return 0;
            }
            if (interactif && !FenetreAttente.confirmer("Restaurer la sauvegarde :\n" + fichier.getFileName()
                    + "\n\nTOUTES les données actuelles (ventes, stock, clients...) seront remplacées\n"
                    + "par celles de cette sauvegarde. Une copie de sécurité des données actuelles\n"
                    + "sera faite avant.\n\nContinuer ?")) {
                return 0;
            }
            attente.afficher("Restauration en cours, ne fermez pas l'ordinateur…");
            postgres = new PostgresEmbarque(dossiers, dossiers.secrets().motDePasseBase());
            if (!postgres.estInitialisee()) {
                postgres.initialiser();
            }
            postgres.demarrer(Lanceur.portLibre(54329));
            postgres.creerBaseSiAbsente();

            Path securite = null;
            if (postgres.contientDesDonnees()) {
                securite = dossiers.sauvegardes().resolve(
                        "noutta_avant_restauration_" + LocalDateTime.now().format(HORODATAGE) + ".dump");
                postgres.sauvegarder(securite);
                Journal.info("Copie de sécurité avant restauration : " + securite);
            }
            postgres.restaurer(fichier);
            Journal.info("Restauration réussie depuis " + fichier);
            attente.fermer();
            FenetreAttente.information("Restauration terminée.\n\nVous pouvez ouvrir NOUTTA Facturier."
                    + (securite == null ? "" : "\n\nCopie des données remplacées : " + securite.getFileName()));
            return 0;
        } catch (Exception e) {
            Journal.erreur("Restauration impossible", e);
            attente.fermer();
            FenetreAttente.erreur("La restauration a échoué. Les données n'ont pas été modifiées.\n\n"
                    + Lanceur.messageLisible(e) + "\n\nDétail technique : " + Journal.fichier());
            return 1;
        } finally {
            if (postgres != null) {
                postgres.arreter();
            }
            attente.fermer();
        }
    }

    private static Path choisirFichier(Path dossierSauvegardes) throws Exception {
        Path[] choix = new Path[1];
        SwingUtilities.invokeAndWait(() -> {
            JFileChooser selecteur = new JFileChooser(Files.isDirectory(dossierSauvegardes)
                    ? dossierSauvegardes.toFile() : null);
            selecteur.setDialogTitle("NOUTTA Facturier - choisir la sauvegarde à restaurer");
            selecteur.setFileFilter(new FileNameExtensionFilter("Sauvegardes NOUTTA (*.dump)", "dump"));
            selecteur.setAcceptAllFileFilterUsed(false);
            if (selecteur.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                File f = selecteur.getSelectedFile();
                choix[0] = f == null ? null : f.toPath();
            }
        });
        return choix[0];
    }
}
