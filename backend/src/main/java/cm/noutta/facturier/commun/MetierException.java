package cm.noutta.facturier.commun;

/**
 * Règle métier non respectée (stock insuffisant, facture déjà validée...).
 * Renvoyée au client en HTTP 422 avec un message lisible par l'utilisateur.
 */
public class MetierException extends RuntimeException {

    public MetierException(String message) {
        super(message);
    }
}
