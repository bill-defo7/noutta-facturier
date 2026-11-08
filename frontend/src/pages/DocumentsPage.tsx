import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { telecharger } from '../lib/api'
import { useDocuments, useParMode, useSynthese } from '../lib/queries'
import { useDiffere } from '../lib/hooks'
import { dates, fcfa, libelles } from '../lib/format'
import { EnTetePage, LignesChargement, Pagination, PastillePaiement, Recherche, Vide } from '../components/ui'
import { Icone } from '../components/Icone'
import { useToast } from '../components/toasts'

const ONGLETS = [
  { valeur: '', libelle: 'Tous' },
  { valeur: 'FACTURE', libelle: 'Factures' },
  { valeur: 'RECU', libelle: 'Reçus' },
  { valeur: 'PROFORMA', libelle: 'Pro forma' },
  { valeur: 'AVOIR', libelle: 'Avoirs' },
]

type Periode = 'jour' | 'semaine' | 'mois' | 'tout'

function bornes(p: Periode): { du?: string; au?: string } {
  const auj = new Date()
  if (p === 'tout') return {}
  const debut = new Date(auj)
  if (p === 'semaine') debut.setDate(auj.getDate() - 6)
  if (p === 'mois') debut.setDate(1)
  return { du: dates.iso(debut), au: dates.iso(auj) }
}

export function DocumentsPage() {
  const toast = useToast()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const type = params.get('type') ?? ''
  const paiement = params.get('paiement') ?? 'TOUS'
  const periode = (params.get('periode') as Periode) ?? 'mois'
  const [texte, setTexte] = useState(params.get('q') ?? '')
  const [page, setPage] = useState(0)
  const q = useDiffere(texte)

  const filtre = useMemo(() => ({ type: type || undefined, paiement, q, page, taille: 15, ...bornes(periode) }), [type, paiement, q, page, periode])
  const { data, isLoading } = useDocuments(filtre)

  const aujourdhui = dates.iso(new Date())
  const { data: synthese } = useSynthese(aujourdhui, aujourdhui)
  const { data: modes } = useParMode(aujourdhui, aujourdhui)
  const encaisse = modes?.reduce((s, m) => s + m.montant, 0) ?? 0

  useEffect(() => setPage(0), [type, paiement, q, periode])

  function changer(cle: string, valeur: string) {
    const p = new URLSearchParams(params)
    if (valeur) p.set(cle, valeur)
    else p.delete(cle)
    setParams(p, { replace: true })
  }

  async function exporter() {
    try {
      await telecharger('/documents/export', 'documents.xlsx', { type: type || undefined, ...bornes(periode) })
    } catch (e) {
      toast.erreur(e)
    }
  }

  return (
    <>
      <EnTetePage
        titre="Factures et reçus"
        sousTitre="Tous les documents émis, numérotés automatiquement"
        actions={
          <>
            <button type="button" className="btn" onClick={exporter}><Icone nom="telecharger" />Exporter en Excel</button>
            <Link className="btn primary" to="/vente"><Icone nom="plus" />Nouvelle vente</Link>
          </>
        }
      />
      <div className="page-body">
        <div className="kpis">
          <div className="card kpi">
            <span className="kpi-label">Encaissé aujourd'hui</span>
            <span className="kpi-value">{fcfa(encaisse)} <small>FCFA</small></span>
            <span className="kpi-note">{modes?.reduce((s, m) => s + m.nombre, 0) ?? 0} paiement(s)</span>
          </div>
          <div className="card kpi">
            <span className="kpi-label">Documents en attente de paiement</span>
            <span className="kpi-value">{synthese?.impayesNombre ?? '—'}</span>
            <button type="button" className="kpi-note" style={{ border: 0, background: 'none', padding: 0, textAlign: 'left', color: 'var(--accent)', cursor: 'pointer' }} onClick={() => changer('paiement', 'NON_PAYE')}>
              Voir les impayés
            </button>
          </div>
          <div className="card kpi">
            <span className="kpi-label">Reste à encaisser</span>
            <span className="kpi-value">{fcfa(synthese?.impayesMontant ?? 0)} <small>FCFA</small></span>
            <span className="kpi-note">Net à payer après acompte IR</span>
          </div>
        </div>

        <section className="card" style={{ overflow: 'hidden' }} aria-label="Liste des documents">
          <div className="tabs" role="tablist" aria-label="Type de document">
            {ONGLETS.map((o) => (
              <button key={o.valeur} type="button" role="tab" aria-selected={type === o.valeur} onClick={() => changer('type', o.valeur)}>
                {o.libelle}
              </button>
            ))}
          </div>
          <div className="toolbar">
            <Recherche label="Rechercher" placeholder="Numéro ou client" valeur={texte} onChange={setTexte} />
            <label>
              <span className="sr-only">Période</span>
              <select className="input" value={periode} onChange={(e) => changer('periode', e.target.value)}>
                <option value="jour">Aujourd'hui</option>
                <option value="semaine">7 derniers jours</option>
                <option value="mois">Ce mois</option>
                <option value="tout">Toutes les dates</option>
              </select>
            </label>
            <label>
              <span className="sr-only">Paiement</span>
              <select className="input" value={paiement} onChange={(e) => changer('paiement', e.target.value === 'TOUS' ? '' : e.target.value)}>
                <option value="TOUS">Tous les paiements</option>
                <option value="NON_PAYE">En attente</option>
                <option value="PARTIEL">Partiellement payés</option>
                <option value="PAYE">Payés</option>
              </select>
            </label>
          </div>
          <div className="table-wrap">
            <table className="table" style={{ minWidth: 880 }}>
              <thead>
                <tr>
                  <th>Numéro</th>
                  <th>Type</th>
                  <th>Date</th>
                  <th>Client</th>
                  <th className="r">Montant TTC (FCFA)</th>
                  <th className="r">Reste à payer</th>
                  <th>Statut</th>
                  <th>Par</th>
                </tr>
              </thead>
              <tbody>
                {isLoading && <LignesChargement colonnes={8} />}
                {data?.contenu.map((d) => (
                  <tr key={d.id} className="clickable" onClick={() => navigate(`/documents/${d.id}`)}>
                    <td className="num" style={{ fontWeight: 600 }}>
                      <Link to={`/documents/${d.id}`} style={{ textDecoration: 'none' }} onClick={(e) => e.stopPropagation()}>
                        {d.numero ?? 'Brouillon'}
                      </Link>
                    </td>
                    <td style={{ color: 'var(--ink-2)' }}>{libelles.type[d.type]}</td>
                    <td className="num" style={{ color: 'var(--ink-2)' }}>{dates.courte(d.date)}</td>
                    <td>{d.clientNom ?? '—'}</td>
                    <td className="r num" style={{ fontWeight: 500 }}>{d.type === 'AVOIR' ? `− ${fcfa(d.totalTtc)}` : fcfa(d.totalTtc)}</td>
                    <td className="r num" style={{ color: 'var(--ink-2)' }}>{d.statutPaiement === 'SANS_OBJET' ? '—' : fcfa(d.resteAPayer)}</td>
                    <td><PastillePaiement statut={d.statutPaiement} statutDoc={d.statut} /></td>
                    <td style={{ color: 'var(--ink-2)', whiteSpace: 'nowrap' }}>{d.creePar}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            {data && data.contenu.length === 0 && (
              <Vide icone="factures" titre="Aucun document">Modifiez les filtres ou la période.</Vide>
            )}
          </div>
          {data && <Pagination page={page} totalPages={data.totalPages} total={data.totalElements} unite="document" onPage={setPage} />}
        </section>
      </div>
    </>
  )
}
