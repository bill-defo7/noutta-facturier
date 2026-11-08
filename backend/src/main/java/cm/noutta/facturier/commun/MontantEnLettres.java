package cm.noutta.facturier.commun;

import java.util.Locale;

/**
 * Écrit un montant en toutes lettres, en français, selon l'orthographe traditionnelle
 * utilisée sur les factures : 139284 → "cent trente-neuf mille deux cent quatre-vingt-quatre".
 *
 * Règles appliquées :
 * - "et" pour 21, 31, 41, 51, 61, 71 (vingt et un, soixante et onze) mais pas 81, 91 ;
 * - "quatre-vingts" et "deux cents" prennent un s s'ils terminent le nombre
 *   ou précèdent million/milliard, mais pas devant "mille" (quatre-vingt mille) ;
 * - "mille" est invariable et jamais précédé de "un" ; million et milliard s'accordent.
 */
public final class MontantEnLettres {

    private static final String[] UNITES = {
            "zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
            "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize"};

    private static final String[] DIZAINES = {
            "", "dix", "vingt", "trente", "quarante", "cinquante", "soixante", "soixante",
            "quatre-vingt", "quatre-vingt"};

    private MontantEnLettres() {
    }

    public static String convertir(long nombre) {
        if (nombre == 0) {
            return UNITES[0];
        }
        if (nombre < 0) {
            return "moins " + convertir(-nombre);
        }
        long milliards = nombre / 1_000_000_000L;
        long reste = nombre % 1_000_000_000L;
        int millions = (int) (reste / 1_000_000);
        int milliers = (int) (reste % 1_000_000 / 1000);
        int unites = (int) (reste % 1000);

        StringBuilder sb = new StringBuilder();
        if (milliards > 0) {
            sb.append(convertir(milliards)).append(milliards > 1 ? " milliards" : " milliard");
        }
        if (millions > 0) {
            ajouter(sb, moinsDeMille(millions, true) + (millions > 1 ? " millions" : " million"));
        }
        if (milliers > 0) {
            ajouter(sb, milliers == 1 ? "mille" : moinsDeMille(milliers, false) + " mille");
        }
        if (unites > 0) {
            ajouter(sb, moinsDeMille(unites, true));
        }
        return sb.toString();
    }

    /**
     * Phrase de facture : "CENT TRENTE-NEUF MILLE DEUX CENT QUATRE-VINGT-QUATRE (139 284) FRANCS CFA, TTC".
     */
    public static String pourFacture(long montant, String mentionTaxes) {
        return (convertir(montant) + " (" + Montants.formater(montant) + ") francs CFA, " + mentionTaxes)
                .toUpperCase(Locale.FRENCH);
    }

    private static void ajouter(StringBuilder sb, String morceau) {
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(morceau);
    }

    /** @param accord true si "cents"/"quatre-vingts" peuvent prendre le s (fin de nombre ou avant million). */
    static String moinsDeMille(int n, boolean accord) {
        int centaines = n / 100;
        int reste = n % 100;
        StringBuilder sb = new StringBuilder();
        if (centaines > 0) {
            if (centaines > 1) {
                sb.append(UNITES[centaines]).append(' ');
            }
            sb.append("cent");
            if (centaines > 1 && reste == 0 && accord) {
                sb.append('s');
            }
        }
        if (reste > 0) {
            ajouter(sb, moinsDeCent(reste, accord));
        }
        return sb.toString();
    }

    static String moinsDeCent(int n, boolean accord) {
        if (n <= 16) {
            return UNITES[n];
        }
        if (n < 20) {
            return "dix-" + UNITES[n - 10];
        }
        int dizaine = n / 10;
        int unite = n % 10;
        String base = DIZAINES[dizaine];

        if (dizaine == 7 || dizaine == 9) {
            // 70-79 et 90-99 se construisent sur 10-19 : soixante-douze, quatre-vingt-dix-sept
            int dix = 10 + unite;
            String suite = dix <= 16 ? UNITES[dix] : "dix-" + UNITES[dix - 10];
            return (dizaine == 7 && unite == 1) ? base + " et " + suite : base + "-" + suite;
        }
        if (unite == 0) {
            return (dizaine == 8 && accord) ? base + "s" : base;
        }
        if (unite == 1 && dizaine != 8) {
            return base + " et un";
        }
        return base + "-" + UNITES[unite];
    }
}
