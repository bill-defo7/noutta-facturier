package cm.noutta.facturier.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import cm.noutta.facturier.commun.Montants;

class CalculateurMontantsTest {

    private static final BigDecimal TVA = new BigDecimal("19.25");
    private static final BigDecimal IR = new BigDecimal("5.50");

    /** Les chiffres exacts de la facture modèle NOUTTA SARL N° 001/NS/2026. */
    @Test
    void reproduitLaFactureModele() {
        List<Long> lignes = List.of(4 * 23_000L, 2 * 4_210L, 3 * 5_460L);

        CalculateurMontants.Totaux t = CalculateurMontants.calculer(lignes, TVA, IR, true);

        assertThat(t.totalHt()).isEqualTo(116_800);
        assertThat(t.montantTva()).isEqualTo(22_484);
        assertThat(t.totalTtc()).isEqualTo(139_284);
        assertThat(t.montantAcompteIr()).isEqualTo(6_424);
        assertThat(t.netAPayer()).isEqualTo(132_860);
    }

    @Test
    void sansAcompteIrLeNetEgaleLeTtc() {
        CalculateurMontants.Totaux t = CalculateurMontants.calculer(List.of(32_420L), TVA, IR, false);

        assertThat(t.montantTva()).isEqualTo(6_241); // 6 240,85 arrondi
        assertThat(t.montantAcompteIr()).isZero();
        assertThat(t.netAPayer()).isEqualTo(t.totalTtc()).isEqualTo(38_661);
    }

    @Test
    void tvaDesactivee() {
        CalculateurMontants.Totaux t = CalculateurMontants.calculer(List.of(1_000L), BigDecimal.ZERO, IR, false);

        assertThat(t.totalTtc()).isEqualTo(1_000);
    }

    @Test
    void arrondiAuFrancLePlusProche() {
        assertThat(Montants.pourcentage(2, new BigDecimal("25"))).isEqualTo(1);   // 0,5 -> 1
        assertThat(Montants.pourcentage(1, new BigDecimal("19.25"))).isZero();     // 0,1925 -> 0
    }

    @Test
    void formatageDesMontants() {
        assertThat(Montants.formater(139_284)).isEqualTo("139 284");
        assertThat(Montants.formater(1_048_200)).isEqualTo("1 048 200");
        assertThat(Montants.formater(25)).isEqualTo("25");
        assertThat(Montants.formater(-6_511)).isEqualTo("-6 511");
        assertThat(Montants.formaterTaux(new BigDecimal("19.25"))).isEqualTo("19,25");
        assertThat(Montants.formaterTaux(new BigDecimal("5.50"))).isEqualTo("5,5");
    }
}
