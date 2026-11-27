package cm.noutta.facturier.bureau;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Petite fenêtre « Démarrage… / Fermeture… » et boîtes de dialogue du lanceur.
 * Sobre, aux couleurs de l'application (bleu #1E3A5F).
 */
final class FenetreAttente {

    static final Color ACCENT = new Color(0x1E, 0x3A, 0x5F);
    private static final Color TEXTE_SECONDAIRE = new Color(0x5B, 0x67, 0x78);

    /** Aucune boîte de dialogue bloquante (vérification automatique). */
    static volatile boolean silencieux;

    private JFrame fenetre;
    private JLabel message;

    static void preparerApparence() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // apparence par défaut
        }
        UIManager.put("OptionPane.yesButtonText", "Oui");
        UIManager.put("OptionPane.noButtonText", "Non");
        UIManager.put("OptionPane.cancelButtonText", "Annuler");
        UIManager.put("OptionPane.okButtonText", "OK");
        UIManager.put("FileChooser.openButtonText", "Ouvrir");
        UIManager.put("FileChooser.cancelButtonText", "Annuler");
    }

    void afficher(String texte) {
        if (GraphicsEnvironment.isHeadless()) {
            Journal.info(texte);
            return;
        }
        surEdt(() -> {
            if (fenetre == null) {
                construire();
            }
            message.setText(texte);
            fenetre.setVisible(true);
            fenetre.toFront();
        });
    }

    void fermer() {
        surEdt(() -> {
            if (fenetre != null) {
                fenetre.dispose();
                fenetre = null;
            }
        });
    }

    private void construire() {
        fenetre = new JFrame("NOUTTA Facturier");
        fenetre.setUndecorated(true);
        fenetre.setIconImages(List.of(icone(16), icone(32), icone(64)));
        fenetre.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        JPanel contenu = new JPanel(new BorderLayout(0, 14));
        contenu.setBackground(Color.WHITE);
        contenu.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(4, 1, 1, 1, ACCENT),
                BorderFactory.createEmptyBorder(26, 30, 26, 30)));

        JLabel titre = new JLabel("NOUTTA Facturier", new ImageIcon(icone(40)), SwingConstants.LEFT);
        titre.setIconTextGap(14);
        titre.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        titre.setForeground(ACCENT);

        message = new JLabel(" ");
        message.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        message.setForeground(TEXTE_SECONDAIRE);

        JProgressBar barre = new JProgressBar();
        barre.setIndeterminate(true);
        barre.setPreferredSize(new Dimension(360, 6));
        barre.setBorderPainted(false);
        barre.setForeground(ACCENT);

        contenu.add(titre, BorderLayout.NORTH);
        contenu.add(message, BorderLayout.CENTER);
        contenu.add(barre, BorderLayout.SOUTH);
        fenetre.setContentPane(contenu);
        fenetre.pack();
        fenetre.setSize(Math.max(fenetre.getWidth(), 420), fenetre.getHeight());
        fenetre.setLocationRelativeTo(null);
        fenetre.setAlwaysOnTop(true);
    }

    // ------------------------------------------------------------- dialogues

    static void erreur(String texte) {
        Journal.info("Message d'erreur affiché : " + texte.replace('\n', ' '));
        if (silencieux || GraphicsEnvironment.isHeadless()) {
            return;
        }
        attendreEdt(() -> JOptionPane.showMessageDialog(null, texte, "NOUTTA Facturier",
                JOptionPane.ERROR_MESSAGE, new ImageIcon(icone(48))));
    }

    static void information(String texte) {
        if (silencieux || GraphicsEnvironment.isHeadless()) {
            Journal.info(texte);
            return;
        }
        attendreEdt(() -> JOptionPane.showMessageDialog(null, texte, "NOUTTA Facturier",
                JOptionPane.INFORMATION_MESSAGE, new ImageIcon(icone(48))));
    }

    static boolean confirmer(String texte) {
        if (silencieux || GraphicsEnvironment.isHeadless()) {
            return false;
        }
        boolean[] reponse = new boolean[1];
        attendreEdt(() -> reponse[0] = JOptionPane.showConfirmDialog(null, texte, "NOUTTA Facturier",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, new ImageIcon(icone(48)))
                == JOptionPane.YES_OPTION);
        return reponse[0];
    }

    /** Logo « NS » dessiné à la volée : aucun fichier image à embarquer. */
    static Image icone(int taille) {
        BufferedImage img = new BufferedImage(taille, taille, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(ACCENT);
        int arrondi = Math.max(4, taille * 7 / 16);
        g.fillRoundRect(0, 0, taille, taille, arrondi, arrondi);
        g.setStroke(new BasicStroke(1f));
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(7, taille * 13 / 32)));
        FontMetrics fm = g.getFontMetrics();
        String texte = "NS";
        int x = (taille - fm.stringWidth(texte)) / 2;
        int y = (taille - fm.getHeight()) / 2 + fm.getAscent();
        g.drawString(texte, x, y);
        g.dispose();
        return img;
    }

    private static void surEdt(Runnable r) {
        if (SwingUtilities.isEventDispatchThread()) {
            r.run();
        } else {
            SwingUtilities.invokeLater(r);
        }
    }

    private static void attendreEdt(Runnable r) {
        if (SwingUtilities.isEventDispatchThread()) {
            r.run();
            return;
        }
        try {
            SwingUtilities.invokeAndWait(r);
        } catch (Exception e) {
            Journal.erreur("Affichage impossible", e);
        }
    }
}
