package cm.noutta.facturier.document;

import java.math.BigDecimal;
import java.util.Collection;

import cm.noutta.facturier.commun.Montants;

/**
 * Calcul des totaux d'un document, identique à la facture modèle NOUTTA :
 *
 *   HT          = somme des lignes (quantité × prix unitaire HT)
 *   TVA         = HT × taux TVA            (arrondi à l'unité)
 *   TTC         = HT + TVA
 *   Acompte IR  = HT × taux IR             (si le client le retient, sinon 0)
 *   Net à payer = TTC − acompte IR
 *
 * Exemple : HT 116 800 → TVA 22 484 → TTC 139 284 → IR 6 424 → net 132 860.
 */
public final class CalculateurMontants {

    private CalculateurMontants() {
    }

    public record Totaux(long totalHt, long montantTva, long totalTtc, long montantAcompteIr, long netAPayer) {
    }

    public static Totaux calculer(Collection<Long> montantsLignesHt, BigDecimal tauxTva, BigDecimal tauxIr,
            boolean appliquerIr) {
        long ht = 0;
        for (long montant : montantsLignesHt) {
            ht = Math.addExact(ht, montant);
        }
        long tva = Montants.pourcentage(ht, tauxTva);
        long ttc = Math.addExact(ht, tva);
        long ir = appliquerIr ? Montants.pourcentage(ht, tauxIr) : 0;
        return new Totaux(ht, tva, ttc, ir, ttc - ir);
    }
}
