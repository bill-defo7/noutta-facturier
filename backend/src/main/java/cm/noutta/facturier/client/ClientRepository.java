package cm.noutta.facturier.client;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClientRepository extends JpaRepository<Client, Long> {

    @Query("""
            select c from Client c
            where (:actif is null or c.actif = :actif)
            and (:q = ''
                   or lower(c.nom) like lower(concat('%', :q, '%'))
                   or lower(c.niu) like lower(concat('%', :q, '%'))
                   or c.telephone like concat('%', :q, '%'))
            order by c.nom
            """)
    Page<Client> rechercher(@Param("q") String q, @Param("actif") Boolean actif, Pageable pageable);
}
