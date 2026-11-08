package cm.noutta.facturier.utilisateur;

/**
 * GERANT : tous les droits (prix, taux, stock, paramètres, avoirs, utilisateurs).
 * VENDEUR : vend, encaisse, consulte ; ne modifie ni prix ni taux.
 */
public enum Role {
    GERANT,
    VENDEUR
}
