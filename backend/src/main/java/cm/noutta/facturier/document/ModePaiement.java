package cm.noutta.facturier.document;

public enum ModePaiement {
    ESPECES("Espèces"),
    MTN_MOMO("MTN Mobile Money"),
    ORANGE_MONEY("Orange Money"),
    CHEQUE("Chèque"),
    VIREMENT("Virement bancaire");

    private final String libelle;

    ModePaiement(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
