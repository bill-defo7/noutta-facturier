package cm.noutta.facturier.utilisateur;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

    Optional<Utilisateur> findByLogin(String login);

    boolean existsByLogin(String login);

    long countByRoleAndActifTrue(Role role);

    List<Utilisateur> findAllByOrderByNomAsc();
}
