package cm.noutta.facturier.rapport;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cm.noutta.facturier.commun.MetierException;
import cm.noutta.facturier.config.AppProperties;
import lombok.RequiredArgsConstructor;

/**
 * Indicateurs de ventes, calculés directement en SQL (rapide même avec des années d'historique).
 *
 * Chiffre d'affaires = factures + reçus validés − avoirs, sur la date du document.
 * Les pro forma et les brouillons ne comptent jamais.
 */
@Service
@RequiredArgsConstructor
public class RapportService {

    private static final int JOURS_MAX = 366;

    private final JdbcTemplate jdbc;
    private final AppProperties proprietes;

    public record Synthese(LocalDate du, LocalDate au, long chiffreAffairesTtc, long chiffreAffairesHt,
            long nombreVentes, long panierMoyen, long montantAvoirs, long impayesMontant, long impayesNombre) {
    }

    public record PointJour(LocalDate jour, long chiffreAffairesTtc, long nombreVentes) {
    }

    public record ArticleVendu(String reference, String designation, String nature, long quantite, long montantHt) {
    }

    public record ParMode(String mode, long montant, long nombre) {
    }

    public record ParVendeur(Long utilisateurId, String nom, long nombreVentes, long chiffreAffairesTtc) {
    }

    public record ParActivite(String activite, long montantHt) {
    }

    @Transactional(readOnly = true)
    public Synthese synthese(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        Synthese s = jdbc.queryForObject("""
                SELECT
                  COALESCE(SUM(CASE WHEN type IN ('FACTURE','RECU') THEN total_ttc END), 0)
                    - COALESCE(SUM(CASE WHEN type = 'AVOIR' THEN total_ttc END), 0) AS ca_ttc,
                  COALESCE(SUM(CASE WHEN type IN ('FACTURE','RECU') THEN total_ht END), 0)
                    - COALESCE(SUM(CASE WHEN type = 'AVOIR' THEN total_ht END), 0) AS ca_ht,
                  COUNT(*) FILTER (WHERE type IN ('FACTURE','RECU')) AS nb_ventes,
                  COALESCE(SUM(CASE WHEN type = 'AVOIR' THEN total_ttc END), 0) AS avoirs
                FROM document
                WHERE statut = 'VALIDE' AND date_document BETWEEN ? AND ?
                """, (rs, i) -> {
            long ca = rs.getLong("ca_ttc");
            long nb = rs.getLong("nb_ventes");
            return new Synthese(du, au, ca, rs.getLong("ca_ht"), nb, nb == 0 ? 0 : Math.round((double) ca / nb),
                    rs.getLong("avoirs"), 0, 0);
        }, du, au);
        // Impayés : à date, toutes périodes confondues (c'est ce qui reste à encaisser aujourd'hui)
        long[] impayes = jdbc.queryForObject("""
                SELECT COALESCE(SUM(net_a_payer - montant_paye - montant_avoirs), 0) AS montant, COUNT(*) AS nombre
                FROM document
                WHERE statut = 'VALIDE' AND type IN ('FACTURE','RECU')
                  AND net_a_payer - montant_paye - montant_avoirs > 0
                """, (rs, i) -> new long[] {rs.getLong("montant"), rs.getLong("nombre")});
        return new Synthese(s.du(), s.au(), s.chiffreAffairesTtc(), s.chiffreAffairesHt(), s.nombreVentes(),
                s.panierMoyen(), s.montantAvoirs(), impayes[0], impayes[1]);
    }

    /** Un point par jour de la période, y compris les jours sans vente (à 0). */
    @Transactional(readOnly = true)
    public List<PointJour> chiffreAffairesParJour(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return jdbc.query("""
                SELECT j::date AS jour,
                       COALESCE(SUM(CASE WHEN d.type = 'AVOIR' THEN -d.total_ttc ELSE d.total_ttc END), 0) AS ca,
                       COUNT(d.id) FILTER (WHERE d.type IN ('FACTURE','RECU')) AS nb
                FROM generate_series(?::date, ?::date, INTERVAL '1 day') AS j
                LEFT JOIN document d
                  ON d.date_document = j::date AND d.statut = 'VALIDE' AND d.type IN ('FACTURE','RECU','AVOIR')
                GROUP BY j
                ORDER BY j
                """, (rs, i) -> new PointJour(rs.getObject("jour", LocalDate.class), rs.getLong("ca"), rs.getLong("nb")),
                du, au);
    }

    /** Articles et services les plus vendus (quantités nettes des avoirs). */
    @Transactional(readOnly = true)
    public List<ArticleVendu> meilleursArticles(LocalDate du, LocalDate au, int limite) {
        verifierPeriode(du, au);
        return jdbc.query("""
                SELECT MIN(l.reference) AS reference,
                       MIN(l.designation) AS designation,
                       CASE WHEN l.article_id IS NOT NULL THEN 'FOURNITURE'
                            WHEN l.tarif_impression_id IS NOT NULL THEN 'IMPRESSION'
                            ELSE 'AUTRE' END AS nature,
                       SUM(CASE WHEN d.type = 'AVOIR' THEN -l.quantite ELSE l.quantite END) AS quantite,
                       SUM(CASE WHEN d.type = 'AVOIR' THEN -l.montant_ht ELSE l.montant_ht END) AS montant_ht
                FROM ligne_document l
                JOIN document d ON d.id = l.document_id
                WHERE d.statut = 'VALIDE' AND d.type IN ('FACTURE','RECU','AVOIR')
                  AND d.date_document BETWEEN ? AND ?
                GROUP BY l.article_id, l.tarif_impression_id,
                         CASE WHEN l.article_id IS NULL AND l.tarif_impression_id IS NULL THEN l.designation END
                ORDER BY montant_ht DESC
                LIMIT ?
                """, (rs, i) -> new ArticleVendu(rs.getString("reference"), rs.getString("designation"),
                rs.getString("nature"), rs.getLong("quantite"), rs.getLong("montant_ht")),
                du, au, Math.max(1, Math.min(limite, 100)));
    }

    /** Encaissements par mode, à la date du paiement (fuseau de la boutique). */
    @Transactional(readOnly = true)
    public List<ParMode> encaissementsParMode(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return jdbc.query("""
                SELECT p.mode, SUM(p.montant) AS montant, COUNT(*) AS nombre
                FROM paiement p
                WHERE (p.date_paiement AT TIME ZONE ?)::date BETWEEN ? AND ?
                GROUP BY p.mode
                ORDER BY montant DESC
                """, (rs, i) -> new ParMode(rs.getString("mode"), rs.getLong("montant"), rs.getLong("nombre")),
                proprietes.fuseauHoraire(), du, au);
    }

    @Transactional(readOnly = true)
    public List<ParVendeur> ventesParVendeur(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return jdbc.query("""
                SELECT u.id, u.nom,
                       COUNT(*) FILTER (WHERE d.type IN ('FACTURE','RECU')) AS nb,
                       SUM(CASE WHEN d.type = 'AVOIR' THEN -d.total_ttc ELSE d.total_ttc END) AS ca
                FROM document d
                JOIN utilisateur u ON u.id = d.valide_par
                WHERE d.statut = 'VALIDE' AND d.type IN ('FACTURE','RECU','AVOIR')
                  AND d.date_document BETWEEN ? AND ?
                GROUP BY u.id, u.nom
                ORDER BY ca DESC
                """, (rs, i) -> new ParVendeur(rs.getLong("id"), rs.getString("nom"), rs.getLong("nb"), rs.getLong("ca")),
                du, au);
    }

    /** Répartition fournitures / impression / autres, en HT. */
    @Transactional(readOnly = true)
    public List<ParActivite> ventesParActivite(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return jdbc.query("""
                SELECT CASE WHEN l.article_id IS NOT NULL THEN 'FOURNITURES'
                            WHEN l.tarif_impression_id IS NOT NULL THEN 'IMPRESSION'
                            ELSE 'AUTRES' END AS activite,
                       SUM(CASE WHEN d.type = 'AVOIR' THEN -l.montant_ht ELSE l.montant_ht END) AS montant
                FROM ligne_document l
                JOIN document d ON d.id = l.document_id
                WHERE d.statut = 'VALIDE' AND d.type IN ('FACTURE','RECU','AVOIR')
                  AND d.date_document BETWEEN ? AND ?
                GROUP BY 1
                ORDER BY montant DESC
                """, (rs, i) -> new ParActivite(rs.getString("activite"), rs.getLong("montant")), du, au);
    }

    private static void verifierPeriode(LocalDate du, LocalDate au) {
        if (du == null || au == null || au.isBefore(du)) {
            throw new MetierException("Période invalide : la date de fin doit suivre la date de début.");
        }
        if (ChronoUnit.DAYS.between(du, au) > JOURS_MAX) {
            throw new MetierException("Période trop longue : " + JOURS_MAX + " jours au maximum.");
        }
    }
}
