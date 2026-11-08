package cm.noutta.facturier.client;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.commun.PageReponse;
import cm.noutta.facturier.commun.RessourceIntrouvableException;
import cm.noutta.facturier.journal.JournalService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClientService {

    private final ClientRepository repository;
    private final JournalService journal;

    public record ClientReponse(Long id, String nom, String adresse, String niu, String telephone, String email,
            boolean retientAcompteIr, boolean actif) {

        public static ClientReponse de(Client c) {
            return new ClientReponse(c.getId(), c.getNom(), c.getAdresse(), c.getNiu(), c.getTelephone(),
                    c.getEmail(), c.isRetientAcompteIr(), c.isActif());
        }
    }

    public record DemandeClient(
            @NotBlank @Size(max = 150) String nom,
            @Size(max = 250) String adresse,
            @Size(max = 40) String niu,
            @Size(max = 40) String telephone,
            @Email @Size(max = 120) String email,
            boolean retientAcompteIr,
            Boolean actif) {
    }

    @Transactional(readOnly = true)
    public PageReponse<ClientReponse> rechercher(String q, Boolean actif, Pageable pageable) {
        String texte = q == null || q.isBlank() ? "" : q.trim();
        return PageReponse.de(repository.rechercher(texte, actif, pageable), ClientReponse::de);
    }

    @Transactional(readOnly = true)
    public ClientReponse lire(Long id) {
        return ClientReponse.de(charger(id));
    }

    /** Le vendeur peut créer un client au comptoir. */
    @Transactional
    public ClientReponse creer(DemandeClient d) {
        Client c = new Client();
        appliquer(c, d);
        return ClientReponse.de(repository.save(c));
    }

    @Transactional
    public ClientReponse modifier(Long id, DemandeClient d) {
        Client c = charger(id);
        boolean irAvant = c.isRetientAcompteIr();
        appliquer(c, d);
        if (d.actif() != null) {
            c.setActif(d.actif());
        }
        if (irAvant != c.isRetientAcompteIr()) {
            journal.tracer("CLIENT_IR_MODIFIE", "client", id, c.getNom() + " retient IR : " + c.isRetientAcompteIr());
        }
        return ClientReponse.de(c);
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public void desactiver(Long id) {
        charger(id).setActif(false);
    }

    public Client charger(Long id) {
        return repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Client", id));
    }

    private static void appliquer(Client c, DemandeClient d) {
        c.setNom(d.nom().trim());
        c.setAdresse(vide(d.adresse()));
        c.setNiu(vide(d.niu()));
        c.setTelephone(vide(d.telephone()));
        c.setEmail(vide(d.email()));
        c.setRetientAcompteIr(d.retientAcompteIr());
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
