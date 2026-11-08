package cm.noutta.facturier.document;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cm.noutta.facturier.parametres.Parametres;

class NumerotationFormatTest {

    private static Parametres parametres() {
        Parametres p = new Parametres();
        p.setPrefixeFacture("NS");
        p.setPrefixeRecu("R");
        p.setPrefixeProforma("PF");
        p.setPrefixeAvoir("AV");
        return p;
    }

    @Test
    void formatsDesNumeros() {
        Parametres p = parametres();
        assertThat(NumerotationService.formater(TypeDocument.FACTURE, 1, 2026, p)).isEqualTo("001/NS/2026");
        assertThat(NumerotationService.formater(TypeDocument.FACTURE, 1234, 2026, p)).isEqualTo("1234/NS/2026");
        assertThat(NumerotationService.formater(TypeDocument.RECU, 148, 2026, p)).isEqualTo("R-0148/2026");
        assertThat(NumerotationService.formater(TypeDocument.PROFORMA, 3, 2026, p)).isEqualTo("PF-003/2026");
        assertThat(NumerotationService.formater(TypeDocument.AVOIR, 1, 2027, p)).isEqualTo("AV-001/2027");
    }
}
