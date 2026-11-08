package cm.noutta.facturier.config;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import cm.noutta.facturier.utilisateur.UtilisateurJwtConverter;

/**
 * Sécurité : API sans état, authentifiée par jeton JWT (en-tête Authorization: Bearer ...).
 * Les droits fins (gérant / vendeur) sont posés sur les services avec @PreAuthorize.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger LOG = LoggerFactory.getLogger(SecurityConfig.class);
    private static final int TAILLE_MIN_SECRET = 32;

    @Bean
    public SecurityFilterChain filtreSecurite(HttpSecurity http, UtilisateurJwtConverter convertisseur) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/connexion").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/parametres/logo").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/api/**", "/actuator/**").authenticated()
                        // Interface React (fichiers statiques) : publique, c'est l'API qui est protégée
                        .anyRequest().permitAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(convertisseur)));
        return http.build();
    }

    @Bean
    public PasswordEncoder encodeurMotDePasse() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecretKey cleJwt(AppProperties proprietes) {
        String secret = proprietes.jwt().secret();
        byte[] octets;
        if (secret == null || secret.isBlank()) {
            octets = new byte[TAILLE_MIN_SECRET];
            new SecureRandom().nextBytes(octets);
            LOG.warn("app.jwt.secret non défini : clé aléatoire générée. Les connexions seront perdues à chaque "
                    + "redémarrage. Définissez JWT_SECRET en production.");
        } else {
            octets = secret.getBytes(StandardCharsets.UTF_8);
            if (octets.length < TAILLE_MIN_SECRET) {
                throw new IllegalStateException("app.jwt.secret doit contenir au moins " + TAILLE_MIN_SECRET + " caractères");
            }
        }
        return new SecretKeySpec(octets, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey cleJwt) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(cleJwt));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey cleJwt) {
        return NimbusJwtDecoder.withSecretKey(cleJwt).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties proprietes) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origines = proprietes.cors() == null ? null : proprietes.cors().originesAutorisees();
        config.setAllowedOrigins(origines == null ? List.of() : origines);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setExposedHeaders(List.of("Content-Disposition"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
