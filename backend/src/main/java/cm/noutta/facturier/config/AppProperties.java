package cm.noutta.facturier.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration propre à l'application (préfixe {@code app} dans application.yml).
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String fuseauHoraire,
        Jwt jwt,
        Admin admin,
        Cors cors,
        Sauvegarde sauvegarde) {

    /** Jeton de connexion : secret HS256 (32 caractères minimum) et durée de validité. */
    public record Jwt(String secret, Duration duree) {
    }

    /**
     * Compte gérant créé au premier démarrage si aucun utilisateur n'existe.
     * reinitialiserMotDePasse=true (une seule fois, puis remettre à false) : remet le mot de passe
     * initial sur ce compte et le réactive. Procédure de secours si le gérant a perdu son mot de passe.
     */
    public record Admin(String login, String nom, String motDePasseInitial, boolean reinitialiserMotDePasse) {
    }

    /** Origines autorisées à appeler l'API (utile en développement avec Vite). */
    public record Cors(List<String> originesAutorisees) {
    }

    /** Sauvegarde automatique de la base avec pg_dump. */
    public record Sauvegarde(
            boolean active,
            String cron,
            String dossier,
            String pgDumpChemin,
            int conservationJours) {
    }
}
