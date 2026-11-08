package cm.noutta.facturier.catalogue;

import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class CatalogueDtos {

    private CatalogueDtos() {
    }

    public record CategorieReponse(Long id, String libelle) {
        public static CategorieReponse de(Categorie c) {
            return new CategorieReponse(c.getId(), c.getLibelle());
        }
    }

    public record DemandeCategorie(@NotBlank @Size(max = 80) String libelle) {
    }

    public record ArticleReponse(Long id, String reference, String designation, Long categorieId,
            String categorie, long prixHt, int quantiteStock, int seuilAlerte, long valeurStockHt,
            EtatStock etat, boolean actif, long version) {

        public static ArticleReponse de(Article a) {
            Categorie c = a.getCategorie();
            return new ArticleReponse(a.getId(), a.getReference(), a.getDesignation(),
                    c == null ? null : c.getId(), c == null ? null : c.getLibelle(),
                    a.getPrixHt(), a.getQuantiteStock(), a.getSeuilAlerte(),
                    (long) a.getQuantiteStock() * a.getPrixHt(), a.etatStock(), a.isActif(), a.getVersion());
        }
    }

    /** Création : la quantité initiale crée un mouvement d'entrée "Stock initial". */
    public record CreationArticle(
            @NotBlank @Size(max = 40) String reference,
            @NotBlank @Size(max = 200) String designation,
            Long categorieId,
            @PositiveOrZero long prixHt,
            @PositiveOrZero int quantiteInitiale,
            @PositiveOrZero int seuilAlerte) {
    }

    /** Modification : la quantité ne se modifie pas ici (entrée de stock ou inventaire). */
    public record ModificationArticle(
            @NotBlank @Size(max = 40) String reference,
            @NotBlank @Size(max = 200) String designation,
            Long categorieId,
            @PositiveOrZero long prixHt,
            @PositiveOrZero int seuilAlerte,
            boolean actif,
            @Min(0) long version) {
    }

    public record StatistiquesReponse(long articlesActifs, long stockBas, long ruptures, long valeurStockHt) {
    }

    public record RapportImport(int crees, int misAJour, List<ErreurImport> erreurs) {
    }

    public record ErreurImport(int ligne, String message) {
    }
}
