package cm.noutta.facturier.document;

public enum TypeDocument {
    /** Facture complète A4 (entreprises, administrations) : TVA et, si besoin, acompte IR. */
    FACTURE("Facture"),
    /** Reçu simplifié A5 pour le client de passage (prix TTC). */
    RECU("Reçu"),
    /** Devis / facture pro forma : ni stock ni paiement. */
    PROFORMA("Facture pro forma"),
    /** Annule tout ou partie d'une facture ou d'un reçu validé. */
    AVOIR("Avoir");

    private final String libelle;

    TypeDocument(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    /** Une vente fait sortir le stock et attend un paiement. */
    public boolean estVente() {
        return this == FACTURE || this == RECU;
    }
}
