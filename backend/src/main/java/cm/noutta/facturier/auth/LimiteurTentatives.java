package cm.noutta.facturier.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Protection contre les essais de mots de passe : après 5 échecs sur un identifiant,
 * il est bloqué 5 minutes. En mémoire : suffisant pour un réseau local de boutique.
 */
@Component
@RequiredArgsConstructor
public class LimiteurTentatives {

    static final int MAX_ECHECS = 5;
    static final Duration BLOCAGE = Duration.ofMinutes(5);

    private final Clock horloge;
    private final Map<String, Etat> etats = new ConcurrentHashMap<>();

    private record Etat(int echecs, Instant bloqueJusqua) {
    }

    /** Minutes restantes de blocage, ou 0 si l'identifiant peut tenter une connexion. */
    public long minutesDeBlocageRestantes(String login) {
        Etat etat = etats.get(login);
        if (etat == null || etat.bloqueJusqua() == null) {
            return 0;
        }
        Duration reste = Duration.between(horloge.instant(), etat.bloqueJusqua());
        if (reste.isNegative() || reste.isZero()) {
            etats.remove(login);
            return 0;
        }
        return Math.max(1, (reste.getSeconds() + 59) / 60);
    }

    public void echec(String login) {
        etats.compute(login, (cle, etat) -> {
            int echecs = (etat == null ? 0 : etat.echecs()) + 1;
            Instant blocage = echecs >= MAX_ECHECS ? horloge.instant().plus(BLOCAGE) : null;
            return new Etat(blocage != null ? 0 : echecs, blocage);
        });
    }

    public void succes(String login) {
        etats.remove(login);
    }
}
