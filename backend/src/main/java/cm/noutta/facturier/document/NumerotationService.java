package cm.noutta.facturier.document;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.parametres.Parametres;
import cm.noutta.facturier.parametres.ParametresDtos.ApercuNumerotation;
import cm.noutta.facturier.parametres.ParametresService;
import lombok.RequiredArgsConstructor;

/**
 * Numérotation légale : séquentielle, sans trou, une série par type et par année.
 *
 * Le compteur est incrémenté par une seule requête atomique (INSERT ... ON CONFLICT DO UPDATE),
 * dans la transaction de validation. La ligne du compteur reste verrouillée jusqu'à la fin :
 * deux postes ne peuvent pas obtenir le même numéro, et si la validation échoue
 * (stock insuffisant...), l'incrément est annulé avec elle : aucun numéro perdu.
 *
 * Formats : facture 001/NS/2026, reçu R-0001/2026, pro forma PF-001/2026, avoir AV-001/2026.
 */
@Service
@RequiredArgsConstructor
public class NumerotationService {

    private static final String SQL_INCREMENT = """
            INSERT INTO compteur (type_document, annee, dernier_numero) VALUES (?, ?, 1)
            ON CONFLICT (type_document, annee)
            DO UPDATE SET dernier_numero = compteur.dernier_numero + 1
            RETURNING dernier_numero
            """;

    private final JdbcTemplate jdbc;
    private final ParametresService parametres;
    private final Clock horloge;

    @Transactional(propagation = Propagation.MANDATORY)
    public String attribuer(TypeDocument type, int annee) {
        Integer numero = jdbc.queryForObject(SQL_INCREMENT, Integer.class, type.name(), annee);
        return formater(type, numero == null ? 1 : numero, annee, parametres.charger());
    }

    @Transactional(readOnly = true)
    public ApercuNumerotation apercu() {
        int annee = LocalDate.now(horloge).getYear();
        Parametres p = parametres.charger();
        return new ApercuNumerotation(
                formater(TypeDocument.FACTURE, prochain(TypeDocument.FACTURE, annee), annee, p),
                formater(TypeDocument.RECU, prochain(TypeDocument.RECU, annee), annee, p),
                formater(TypeDocument.PROFORMA, prochain(TypeDocument.PROFORMA, annee), annee, p),
                formater(TypeDocument.AVOIR, prochain(TypeDocument.AVOIR, annee), annee, p));
    }

    private int prochain(TypeDocument type, int annee) {
        Integer dernier = jdbc.query(
                "SELECT dernier_numero FROM compteur WHERE type_document = ? AND annee = ?",
                rs -> rs.next() ? rs.getInt(1) : 0, type.name(), annee);
        return (dernier == null ? 0 : dernier) + 1;
    }

    public static String formater(TypeDocument type, int numero, int annee, Parametres p) {
        return switch (type) {
            case FACTURE -> String.format("%03d/%s/%d", numero, p.getPrefixeFacture(), annee);
            case RECU -> String.format("%s-%04d/%d", p.getPrefixeRecu(), numero, annee);
            case PROFORMA -> String.format("%s-%03d/%d", p.getPrefixeProforma(), numero, annee);
            case AVOIR -> String.format("%s-%03d/%d", p.getPrefixeAvoir(), numero, annee);
        };
    }
}
