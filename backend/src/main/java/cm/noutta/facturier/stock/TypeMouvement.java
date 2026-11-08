package cm.noutta.facturier.stock;

public enum TypeMouvement {
    /** Réception de marchandise, stock initial. */
    ENTREE,
    /** Vente (facture ou reçu validé). */
    SORTIE,
    /** Correction après inventaire. */
    AJUSTEMENT,
    /** Retour client (avoir). */
    RETOUR
}
