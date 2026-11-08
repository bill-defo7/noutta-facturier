package cm.noutta.facturier.commun;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculs et affichage des montants en FCFA (entiers, sans centimes).
 */
public final class Montants {

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private Montants() {
    }

    /** base × taux % arrondi à l'unité la plus proche (0,5 arrondi au-dessus). */
    public static long pourcentage(long base, BigDecimal tauxPourcent) {
        if (base == 0 || tauxPourcent == null || tauxPourcent.signum() == 0) {
            return 0;
        }
        return BigDecimal.valueOf(base)
                .multiply(tauxPourcent)
                .divide(CENT, 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    /** 139284 → "139 284" (espace simple : lisible à l'écran, en PDF et dans Excel). */
    public static String formater(long montant) {
        String chiffres = Long.toString(Math.abs(montant));
        StringBuilder sb = new StringBuilder();
        int debut = chiffres.length() % 3;
        if (debut > 0) {
            sb.append(chiffres, 0, debut);
        }
        for (int i = debut; i < chiffres.length(); i += 3) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(chiffres, i, i + 3);
        }
        return (montant < 0 ? "-" : "") + sb;
    }

    /** 19.25 → "19,25" ; 5.50 → "5,5" ; 20.00 → "20". */
    public static String formaterTaux(BigDecimal taux) {
        return taux.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
