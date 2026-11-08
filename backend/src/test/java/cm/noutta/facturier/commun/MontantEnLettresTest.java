package cm.noutta.facturier.commun;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class MontantEnLettresTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "0 | zéro",
            "1 | un",
            "16 | seize",
            "17 | dix-sept",
            "21 | vingt et un",
            "70 | soixante-dix",
            "71 | soixante et onze",
            "77 | soixante-dix-sept",
            "80 | quatre-vingts",
            "81 | quatre-vingt-un",
            "90 | quatre-vingt-dix",
            "91 | quatre-vingt-onze",
            "99 | quatre-vingt-dix-neuf",
            "100 | cent",
            "101 | cent un",
            "200 | deux cents",
            "280 | deux cent quatre-vingts",
            "1000 | mille",
            "1001 | mille un",
            "2000 | deux mille",
            "21000 | vingt et un mille",
            "80000 | quatre-vingt mille",
            "200000 | deux cent mille",
            "1000000 | un million",
            "2000000 | deux millions",
            "80000000 | quatre-vingts millions",
            "1001000 | un million mille",
            "139284 | cent trente-neuf mille deux cent quatre-vingt-quatre",
            "132860 | cent trente-deux mille huit cent soixante",
            "1000000000 | un milliard"
    })
    void convertit(long nombre, String attendu) {
        assertThat(MontantEnLettres.convertir(nombre)).isEqualTo(attendu);
    }

    @Test
    void phraseDeLaFactureModele() {
        assertThat(MontantEnLettres.pourFacture(139284, "TTC"))
                .isEqualTo("CENT TRENTE-NEUF MILLE DEUX CENT QUATRE-VINGT-QUATRE (139 284) FRANCS CFA, TTC");
    }
}
