package cm.noutta.facturier.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Horloge unique de l'application, sur le fuseau de la boutique (Africa/Douala).
 * Toutes les dates métier (date de facture, année de numérotation) en dépendent,
 * quel que soit le fuseau configuré sur le PC serveur. Injectable dans les tests.
 */
@Configuration
public class HorlogeConfig {

    @Bean
    public Clock horloge(AppProperties proprietes) {
        return Clock.system(ZoneId.of(proprietes.fuseauHoraire()));
    }
}
