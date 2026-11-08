package cm.noutta.facturier.impression;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TarifImpressionRepository extends JpaRepository<TarifImpression, Long> {

    List<TarifImpression> findAllByActifTrueOrderByCategorieAscOrdreAscIdAsc();

    @Query("""
            select t from TarifImpression t
            where t.actif = true and t.categorie = :categorie
              and t.couleur = :couleur and t.format = :format and t.rectoVerso = :rectoVerso
            """)
    Optional<TarifImpression> trouver(@Param("categorie") TarifImpression.Categorie categorie,
            @Param("couleur") TarifImpression.Couleur couleur,
            @Param("format") TarifImpression.Format format,
            @Param("rectoVerso") boolean rectoVerso);

    default Optional<TarifImpression> trouverImpression(TarifImpression.Couleur couleur,
            TarifImpression.Format format, boolean rectoVerso) {
        return trouver(TarifImpression.Categorie.IMPRESSION, couleur, format, rectoVerso);
    }
}
