package cm.noutta.facturier.impression;

import java.util.List;

import cm.noutta.facturier.impression.TarifImpression.Categorie;
import cm.noutta.facturier.impression.TarifImpression.Couleur;
import cm.noutta.facturier.impression.TarifImpression.Format;
import cm.noutta.facturier.impression.TarifImpression.Unite;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class ImpressionDtos {

    private ImpressionDtos() {
    }

    public record TarifReponse(Long id, Categorie categorie, String libelle, Couleur couleur, Format format,
            Boolean rectoVerso, long prixUnitaire, Unite unite, int ordre) {

        public static TarifReponse de(TarifImpression t) {
            return new TarifReponse(t.getId(), t.getCategorie(), t.getLibelle(), t.getCouleur(), t.getFormat(),
                    t.getRectoVerso(), t.getPrixUnitaire(), t.getUnite(), t.getOrdre());
        }
    }

    /** Pour une IMPRESSION, couleur, format et rectoVerso sont obligatoires. */
    public record DemandeTarif(
            @NotNull Categorie categorie,
            @NotBlank @Size(max = 120) String libelle,
            Couleur couleur,
            Format format,
            Boolean rectoVerso,
            @PositiveOrZero long prixUnitaire,
            @NotNull Unite unite,
            int ordre) {
    }

    /** Calcul d'un travail d'impression au comptoir. */
    public record DemandeCalcul(
            @NotNull Couleur couleur,
            @NotNull Format format,
            boolean rectoVerso,
            @Positive @Max(100_000) int pages,
            @Positive @Max(10_000) int exemplaires,
            List<Long> finitionIds) {
    }

    /** Ligne prête à être ajoutée à une vente (tarifImpressionId + quantité). */
    public record LigneCalculee(Long tarifImpressionId, String designation, int quantite, long prixUnitaireHt,
            long montantHt) {
    }

    public record ResultatCalcul(List<LigneCalculee> lignes, long totalHt) {
    }
}
