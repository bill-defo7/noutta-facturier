package cm.noutta.facturier.document;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class DocumentDtos {

    private DocumentDtos() {
    }

    // ------------------------------------------------------------------ requêtes

    /**
     * Ligne saisie. Trois cas :
     * - articleId : article du catalogue (prix du catalogue) ;
     * - tarifImpressionId : service d'impression ou finition (prix de la grille) ;
     * - ni l'un ni l'autre : ligne libre (gérant uniquement, désignation et prix obligatoires).
     * Le prix envoyé n'est pris en compte que pour le gérant.
     */
    public record DemandeLigne(
            Long articleId,
            Long tarifImpressionId,
            @Size(max = 40) String reference,
            @Size(max = 250) String designation,
            @Positive @Max(1_000_000) int quantite,
            @PositiveOrZero Long prixUnitaireHt) {
    }

    /**
     * Brouillon de document.
     * Client : clientId (fiche enregistrée) ou clientNom (saisie libre) ; rien = client de passage.
     * appliquerAcompteIr : null = selon la fiche client.
     */
    public record DemandeDocument(
            @NotNull TypeDocument type,
            Long clientId,
            @Size(max = 150) String clientNom,
            @Size(max = 250) String clientAdresse,
            @Size(max = 40) String clientNiu,
            @Size(max = 200) String objet,
            Boolean appliquerAcompteIr,
            @NotEmpty @Size(max = 200) List<@Valid DemandeLigne> lignes) {
    }

    public record DemandePaiement(
            @NotNull ModePaiement mode,
            @Positive long montant,
            @Positive Long montantRecu,
            @Size(max = 80) String reference,
            @Size(max = 80) String banque,
            @Size(max = 60) String numeroCompte) {
    }

    /** Vente au comptoir en une seule opération : création + validation + encaissement. */
    public record DemandeVente(
            @NotNull @Valid DemandeDocument document,
            @Valid DemandePaiement paiement) {
    }

    public record DemandeLigneAvoir(@NotNull Long ligneOrigineId, @Positive int quantite) {
    }

    /** lignes vide ou absent = avoir total (tout ce qui n'a pas encore été rendu). */
    public record DemandeAvoir(
            @NotNull @Size(min = 3, max = 300) String motif,
            List<@Valid DemandeLigneAvoir> lignes) {
    }

    // ------------------------------------------------------------------ réponses

    public record LigneReponse(Long id, int ordre, Long articleId, Long tarifImpressionId, Long ligneOrigineId,
            String reference, String designation, int quantite, long prixUnitaireHt, long montantHt) {

        static LigneReponse de(LigneDocument l) {
            return new LigneReponse(l.getId(), l.getOrdre(), l.getArticleId(), l.getTarifImpressionId(),
                    l.getLigneOrigineId(), l.getReference(), l.getDesignation(), l.getQuantite(),
                    l.getPrixUnitaireHt(), l.getMontantHt());
        }
    }

    public record PaiementReponse(Long id, Instant date, ModePaiement mode, long montant, Long montantRecu,
            long monnaieRendue, String reference, String banque, String numeroCompte) {

        static PaiementReponse de(Paiement p) {
            return new PaiementReponse(p.getId(), p.getDatePaiement(), p.getMode(), p.getMontant(),
                    p.getMontantRecu(), p.monnaieRendue(), p.getReference(), p.getBanque(), p.getNumeroCompte());
        }
    }

    /** Résumé pour les listes. */
    public record DocumentResume(Long id, TypeDocument type, String numero, StatutDocument statut,
            LocalDate date, String clientNom, long totalTtc, long netAPayer, long resteAPayer,
            StatutPaiement statutPaiement, String creePar, Instant creeLe) {

        static DocumentResume de(Document d) {
            return new DocumentResume(d.getId(), d.getType(), d.getNumero(), d.getStatut(), d.getDateDocument(),
                    d.getClientNom(), d.getTotalTtc(), d.getNetAPayer(), d.resteAPayer(), d.statutPaiement(),
                    d.getCreePar().getNom(), d.getCreeLe());
        }
    }

    public record DocumentReponse(
            Long id, TypeDocument type, String numero, StatutDocument statut, LocalDate date,
            Long clientId, String clientNom, String clientAdresse, String clientNiu, String objet,
            BigDecimal tauxTva, BigDecimal tauxAcompteIr, boolean appliqueAcompteIr,
            long totalHt, long montantTva, long totalTtc, long montantAcompteIr, long netAPayer,
            long montantPaye, long montantAvoirs, long resteAPayer, StatutPaiement statutPaiement,
            String montantEnLettres,
            Long documentOrigineId, String documentOrigineNumero, String motif,
            String creePar, Instant creeLe, String validePar, Instant valideLe, long version,
            List<LigneReponse> lignes, List<PaiementReponse> paiements, List<DocumentResume> avoirs) {
    }
}
