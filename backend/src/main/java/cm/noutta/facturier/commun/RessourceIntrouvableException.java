package cm.noutta.facturier.commun;

/** Élément demandé inexistant : renvoyé en HTTP 404. */
public class RessourceIntrouvableException extends RuntimeException {

    public RessourceIntrouvableException(String quoi, Object id) {
        super(quoi + " introuvable (id " + id + ")");
    }
}
