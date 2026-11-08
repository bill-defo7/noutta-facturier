package cm.noutta.facturier.config;

import java.io.IOException;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Sert l'application React (routage côté navigateur) : une URL comme /factures/12,
 * rechargée dans le navigateur, renvoie index.html au lieu d'une erreur 404.
 * Inactif tant que le build React n'est pas embarqué dans le jar (profil avec-frontend).
 */
@Component
public class SpaFiltre extends OncePerRequestFilter {

    private final boolean frontendPresent = new ClassPathResource("static/index.html").exists();

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String chemin = requete.getRequestURI().substring(requete.getContextPath().length());
        if (frontendPresent && estRouteFrontend(requete.getMethod(), chemin)) {
            requete.getRequestDispatcher("/index.html").forward(requete, reponse);
            return;
        }
        chaine.doFilter(requete, reponse);
    }

    private static boolean estRouteFrontend(String methode, String chemin) {
        if (!"GET".equals(methode) || chemin.isEmpty() || "/".equals(chemin)) {
            return false;
        }
        if (chemin.startsWith("/api") || chemin.startsWith("/actuator") || chemin.startsWith("/error")) {
            return false;
        }
        // Un fichier (app.js, logo.png, favicon.ico...) a une extension : on le laisse passer
        String dernierSegment = chemin.substring(chemin.lastIndexOf('/') + 1);
        return !dernierSegment.contains(".");
    }
}
