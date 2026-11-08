package cm.noutta.facturier.parametres;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ParametresDtos {

    private ParametresDtos() {
    }

    public record ParametresReponse(
            String raisonSociale, String activites, String rc, String niu, String boitePostale, String ville,
            String email, String telephone1, String telephone2, boolean logoPresent,
            boolean tvaActive, BigDecimal tauxTva, BigDecimal tauxAcompteIr,
            String prefixeFacture, String prefixeRecu, String prefixeProforma, String prefixeAvoir,
            String montantLettresBase, String objetParDefaut, String mentionBasPage, long version) {

        public static ParametresReponse de(Parametres p) {
            return new ParametresReponse(p.getRaisonSociale(), p.getActivites(), p.getRc(), p.getNiu(),
                    p.getBoitePostale(), p.getVille(), p.getEmail(), p.getTelephone1(), p.getTelephone2(),
                    p.getLogoType() != null, p.isTvaActive(), p.getTauxTva(), p.getTauxAcompteIr(),
                    p.getPrefixeFacture(), p.getPrefixeRecu(), p.getPrefixeProforma(), p.getPrefixeAvoir(),
                    p.getMontantLettresBase(), p.getObjetParDefaut(), p.getMentionBasPage(), p.getVersion());
        }
    }

    public record ModificationParametres(
            @NotBlank @Size(max = 150) String raisonSociale,
            @Size(max = 1000) String activites,
            @Size(max = 60) String rc,
            @Size(max = 40) String niu,
            @Size(max = 80) String boitePostale,
            @NotBlank @Size(max = 80) String ville,
            @Email @Size(max = 120) String email,
            @Size(max = 40) String telephone1,
            @Size(max = 40) String telephone2,
            boolean tvaActive,
            @NotNull @DecimalMin("0") @DecimalMax("99.99") BigDecimal tauxTva,
            @NotNull @DecimalMin("0") @DecimalMax("99.99") BigDecimal tauxAcompteIr,
            @NotBlank @Size(max = 10) @Pattern(regexp = "[A-Za-z0-9]+") String prefixeFacture,
            @NotBlank @Size(max = 10) @Pattern(regexp = "[A-Za-z0-9]+") String prefixeRecu,
            @NotBlank @Size(max = 10) @Pattern(regexp = "[A-Za-z0-9]+") String prefixeProforma,
            @NotBlank @Size(max = 10) @Pattern(regexp = "[A-Za-z0-9]+") String prefixeAvoir,
            @NotBlank @Pattern(regexp = "TTC|NET") String montantLettresBase,
            @Size(max = 200) String objetParDefaut,
            @Size(max = 300) String mentionBasPage,
            /** Version lue : refus si un autre poste a modifié entre-temps. */
            @NotNull Long version) {
    }

    /** Aperçu du prochain numéro de chaque type de document (écran Paramètres). */
    public record ApercuNumerotation(String facture, String recu, String proforma, String avoir) {
    }
}
