package cm.noutta.facturier.catalogue;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategorieRepository extends JpaRepository<Categorie, Long> {

    @Query("select c from Categorie c where lower(c.libelle) = lower(:libelle)")
    Optional<Categorie> trouverParLibelle(@Param("libelle") String libelle);

    List<Categorie> findAllByOrderByLibelleAsc();
}
