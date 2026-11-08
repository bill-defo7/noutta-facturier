package cm.noutta.facturier.impression;

import java.util.ArrayList;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.commun.Montants;
import cm.noutta.facturier.commun.RessourceIntrouvableException;
import cm.noutta.facturier.impression.ImpressionDtos.DemandeCalcul;
import cm.noutta.facturier.impression.ImpressionDtos.DemandeTarif;
import cm.noutta.facturier.impression.ImpressionDtos.LigneCalculee;
import cm.noutta.facturier.impression.ImpressionDtos.ResultatCalcul;
import cm.noutta.facturier.impression.ImpressionDtos.TarifReponse;
import cm.noutta.facturier.impression.TarifImpression.Categorie;
import cm.noutta.facturier.journal.JournalService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ImpressionService {

    private final TarifImpressionRepository repository;
    private final JournalService journal;

    @Transactional(readOnly = true)
    public List<TarifReponse> tarifs() {
        return repository.findAllByActifTrueOrderByCategorieAscOrdreAscIdAsc().stream().map(TarifReponse::de).toList();
    }

    /**
     * Calcule les lignes d'un travail d'impression, avec les prix de la grille.
     * Les lignes renvoyées s'ajoutent telles quelles à une vente.
     */
    @Transactional(readOnly = true)
    public ResultatCalcul calculer(DemandeCalcul d) {
        TarifImpression tarif = repository.trouverImpression(d.couleur(), d.format(), d.rectoVerso())
                .orElseThrow(() -> new MetierException("Aucun tarif défini pour " + libelle(d)
                        + ". Ajoutez-le dans Paramètres > Tarifs d'impression."));
        int pages = Math.multiplyExact(d.pages(), d.exemplaires());
        List<LigneCalculee> lignes = new ArrayList<>();
        lignes.add(ligne(tarif, pages));
        if (d.finitionIds() != null) {
            for (Long id : d.finitionIds()) {
                TarifImpression f = repository.findById(id)
                        .filter(t -> t.isActif() && t.getCategorie() == Categorie.FINITION)
                        .orElseThrow(() -> new RessourceIntrouvableException("Finition", id));
                int quantite = f.getUnite() == TarifImpression.Unite.DOCUMENT ? d.exemplaires() : pages;
                lignes.add(ligne(f, quantite));
            }
        }
        long total = lignes.stream().mapToLong(LigneCalculee::montantHt).sum();
        return new ResultatCalcul(lignes, total);
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public TarifReponse creer(DemandeTarif d) {
        TarifImpression t = new TarifImpression();
        appliquer(t, d);
        return TarifReponse.de(repository.saveAndFlush(t));
    }

    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public TarifReponse modifier(Long id, DemandeTarif d) {
        TarifImpression t = charger(id);
        long ancienPrix = t.getPrixUnitaire();
        appliquer(t, d);
        if (ancienPrix != t.getPrixUnitaire()) {
            journal.tracer("TARIF_MODIFIE", "tarif_impression", id, t.getLibelle() + " : "
                    + Montants.formater(ancienPrix) + " -> " + Montants.formater(t.getPrixUnitaire()) + " FCFA");
        }
        repository.flush();
        return TarifReponse.de(t);
    }

    /** Désactivation (les ventes passées gardent leur tarif). */
    @PreAuthorize("hasRole('GERANT')")
    @Transactional
    public void supprimer(Long id) {
        charger(id).setActif(false);
    }

    private void appliquer(TarifImpression t, DemandeTarif d) {
        if (d.categorie() == Categorie.IMPRESSION
                && (d.couleur() == null || d.format() == null || d.rectoVerso() == null)) {
            throw new MetierException("Pour une impression, précisez la couleur, le format et la face.");
        }
        t.setCategorie(d.categorie());
        t.setLibelle(d.libelle().trim());
        boolean impression = d.categorie() == Categorie.IMPRESSION;
        t.setCouleur(impression ? d.couleur() : null);
        t.setFormat(impression ? d.format() : null);
        t.setRectoVerso(impression ? d.rectoVerso() : null);
        t.setPrixUnitaire(d.prixUnitaire());
        t.setUnite(d.unite());
        t.setOrdre(d.ordre());
    }

    private TarifImpression charger(Long id) {
        return repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Tarif", id));
    }

    private static LigneCalculee ligne(TarifImpression t, int quantite) {
        return new LigneCalculee(t.getId(), t.getLibelle(), quantite, t.getPrixUnitaire(),
                Math.multiplyExact(quantite, t.getPrixUnitaire()));
    }

    private static String libelle(DemandeCalcul d) {
        return (d.couleur() == TarifImpression.Couleur.NB ? "N/B" : "couleur") + " " + d.format() + " "
                + (d.rectoVerso() ? "recto-verso" : "recto");
    }
}
