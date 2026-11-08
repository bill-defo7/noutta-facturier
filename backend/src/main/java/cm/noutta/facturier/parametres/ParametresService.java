package cm.noutta.facturier.parametres;

import java.io.IOException;
import java.time.Clock;
import java.util.Set;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.journal.JournalService;
import cm.noutta.facturier.parametres.ParametresDtos.ModificationParametres;
import cm.noutta.facturier.parametres.ParametresDtos.ParametresReponse;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ParametresService {

    private static final long TAILLE_MAX_LOGO = 1024L * 1024L;
    private static final Set<String> TYPES_LOGO = Set.of("image/png", "image/jpeg");

    private final ParametresRepository repository;
    private final JournalService journal;
    private final Clock horloge;

    /** Paramètres courants (entité gérée, à utiliser dans une transaction). */
    @Transactional(readOnly = true)
    public Parametres charger() {
        return repository.findById(Parametres.ID_UNIQUE)
                .orElseThrow(() -> new IllegalStateException("Paramètres absents : la migration V2 n'a pas été appliquée"));
    }

    @Transactional(readOnly = true)
    public ParametresReponse lire() {
        return ParametresReponse.de(charger());
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public ParametresReponse modifier(ModificationParametres m) {
        Parametres p = charger();
        if (p.getVersion() != m.version()) {
            throw new OptimisticLockingFailureException("Paramètres modifiés sur un autre poste");
        }
        String avant = "TVA " + p.getTauxTva() + " (active=" + p.isTvaActive() + "), IR " + p.getTauxAcompteIr();
        p.setRaisonSociale(m.raisonSociale().trim());
        p.setActivites(vide(m.activites()));
        p.setRc(vide(m.rc()));
        p.setNiu(vide(m.niu()));
        p.setBoitePostale(vide(m.boitePostale()));
        p.setVille(m.ville().trim());
        p.setEmail(vide(m.email()));
        p.setTelephone1(vide(m.telephone1()));
        p.setTelephone2(vide(m.telephone2()));
        p.setTvaActive(m.tvaActive());
        p.setTauxTva(m.tauxTva());
        p.setTauxAcompteIr(m.tauxAcompteIr());
        p.setPrefixeFacture(m.prefixeFacture().trim());
        p.setPrefixeRecu(m.prefixeRecu().trim());
        p.setPrefixeProforma(m.prefixeProforma().trim());
        p.setPrefixeAvoir(m.prefixeAvoir().trim());
        p.setMontantLettresBase(m.montantLettresBase());
        p.setObjetParDefaut(vide(m.objetParDefaut()));
        p.setMentionBasPage(vide(m.mentionBasPage()));
        p.setModifieLe(horloge.instant());
        String apres = "TVA " + p.getTauxTva() + " (active=" + p.isTvaActive() + "), IR " + p.getTauxAcompteIr();
        journal.tracer("PARAMETRES_MODIFIES", "parametres", 1L, avant.equals(apres) ? null : avant + " -> " + apres);
        repository.flush();
        return ParametresReponse.de(p);
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public void enregistrerLogo(MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new MetierException("Aucun fichier reçu.");
        }
        if (fichier.getSize() > TAILLE_MAX_LOGO) {
            throw new MetierException("Logo trop lourd (1 Mo maximum).");
        }
        String type = fichier.getContentType();
        if (type == null || !TYPES_LOGO.contains(type)) {
            throw new MetierException("Format de logo non accepté : utilisez PNG ou JPG.");
        }
        Parametres p = charger();
        try {
            p.setLogo(fichier.getBytes());
        } catch (IOException e) {
            throw new MetierException("Lecture du fichier impossible.");
        }
        p.setLogoType(type);
        p.setModifieLe(horloge.instant());
        journal.tracer("LOGO_MODIFIE", "parametres", 1L, null);
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public void supprimerLogo() {
        Parametres p = charger();
        p.setLogo(null);
        p.setLogoType(null);
        p.setModifieLe(horloge.instant());
    }

    public record Logo(byte[] contenu, String type) {
    }

    @Transactional(readOnly = true)
    public Logo logo() {
        Parametres p = charger();
        return p.getLogoType() == null ? null : new Logo(p.getLogo(), p.getLogoType());
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
