import { useMemo, useState } from 'react'
import { telecharger } from '../lib/api'
import { useMeilleursArticles, useParActivite, useParJour, useParMode, useParVendeur, useSynthese } from '../lib/queries'
import { dates, fcfa, libelles } from '../lib/format'
import { Champ, EnTetePage, Segmente, Vide } from '../components/ui'
import { Icone } from '../components/Icone'
import { useToast } from '../components/toasts'

type Periode = 'jour' | 'semaine' | 'mois' | 'precedent' | 'libre'

function bornes(p: Periode, libre: { du: string; au: string }) {
  const auj = new Date()
  if (p === 'libre') return libre
  if (p === 'jour') return { du: dates.iso(auj), au: dates.iso(auj) }
  if (p === 'semaine') {
    const d = new Date(auj)
    d.setDate(auj.getDate() - 6)
    return { du: dates.iso(d), au: dates.iso(auj) }
  }
  if (p === 'precedent') {
    const debut = new Date(auj.getFullYear(), auj.getMonth() - 1, 1)
    const fin = new Date(auj.getFullYear(), auj.getMonth(), 0)
    return { du: dates.iso(debut), au: dates.iso(fin) }
  }
  return { du: dates.iso(new Date(auj.getFullYear(), auj.getMonth(), 1)), au: dates.iso(auj) }
}

const ACTIVITE = { FOURNITURES: 'Fournitures', IMPRESSION: 'Impression', AUTRES: 'Autres' } as const
const NATURE: Record<string, string> = { FOURNITURE: 'Fourniture', IMPRESSION: 'Service', AUTRE: 'Autre' }

/** Graduation « ronde » de l'axe vertical (en milliers de FCFA). */
function echelle(max: number) {
  if (max <= 0) return 1000
  const brut = max / 4
  const p = 10 ** Math.floor(Math.log10(brut))
  const pas = [1, 2, 2.5, 5, 10].map((m) => m * p).find((v) => v >= brut) ?? brut
  return pas * 4
}

export function RapportsPage() {
  const toast = useToast()
  const [periode, setPeriode] = useState<Periode>('mois')
  const [libre, setLibre] = useState(() => bornes('mois', { du: '', au: '' }))
  const { du, au } = useMemo(() => bornes(periode, libre), [periode, libre])

  const { data: s } = useSynthese(du, au)
  const { data: jours } = useParJour(du, au)
  const { data: top } = useMeilleursArticles(du, au)
  const { data: modes } = useParMode(du, au)
  const { data: vendeurs } = useParVendeur(du, au)
  const { data: activites } = useParActivite(du, au)

  const max = echelle(Math.max(0, ...(jours ?? []).map((j) => j.chiffreAffairesTtc)))
  const totalModes = modes?.reduce((t, m) => t + m.montant, 0) ?? 0
  const totalActivites = activites?.reduce((t, a) => t + Math.max(0, a.montantHt), 0) ?? 0
  const etiquetteTous = (jours?.length ?? 0) <= 16 ? 1 : Math.ceil((jours?.length ?? 1) / 12)

  return (
    <>
      <EnTetePage
        titre="Rapports"
        sousTitre={`Du ${dates.courte(du)} au ${dates.courte(au)}`}
        actions={
          <>
            <Segmente<Periode>
              label="Période"
              valeur={periode}
              onChange={setPeriode}
              options={[
                { valeur: 'jour', libelle: "Aujourd'hui" },
                { valeur: 'semaine', libelle: '7 jours' },
                { valeur: 'mois', libelle: 'Ce mois' },
                { valeur: 'precedent', libelle: 'Mois dernier' },
                { valeur: 'libre', libelle: 'Personnalisée' },
              ]}
            />
            <button type="button" className="btn" onClick={() => telecharger('/rapports/export', `rapport_${du}_${au}.xlsx`, { du, au }).catch(toast.erreur)}>
              <Icone nom="telecharger" />Exporter
            </button>
          </>
        }
      />
      <div className="page-body">
        {periode === 'libre' && (
          <div className="card card-body form-grid" style={{ maxWidth: 520 }}>
            <Champ label="Du"><input className="input" type="date" value={libre.du} max={libre.au} onChange={(e) => setLibre((l) => ({ ...l, du: e.target.value }))} /></Champ>
            <Champ label="Au"><input className="input" type="date" value={libre.au} min={libre.du} onChange={(e) => setLibre((l) => ({ ...l, au: e.target.value }))} /></Champ>
          </div>
        )}

        <div className="kpis">
          <div className="card kpi"><span className="kpi-label">Chiffre d'affaires TTC</span><span className="kpi-value">{fcfa(s?.chiffreAffairesTtc ?? 0)} <small>FCFA</small></span><span className="kpi-note num">{fcfa(s?.chiffreAffairesHt ?? 0)} HT</span></div>
          <div className="card kpi"><span className="kpi-label">Nombre de ventes</span><span className="kpi-value">{s?.nombreVentes ?? '—'}</span>{!!s?.montantAvoirs && <span className="kpi-note num">Avoirs : − {fcfa(s.montantAvoirs)}</span>}</div>
          <div className="card kpi"><span className="kpi-label">Panier moyen</span><span className="kpi-value">{fcfa(s?.panierMoyen ?? 0)} <small>FCFA</small></span></div>
          <div className="card kpi"><span className="kpi-label">Impayés à ce jour</span><span className="kpi-value" style={{ color: s?.impayesMontant ? 'var(--warn)' : undefined }}>{fcfa(s?.impayesMontant ?? 0)} <small>FCFA</small></span><span className="kpi-note">{s?.impayesNombre ?? 0} document(s)</span></div>
        </div>

        <section className="card card-body" aria-labelledby="t-jours" style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'baseline', justifyContent: 'space-between', gap: 8 }}>
            <h2 id="t-jours" className="card-title">Chiffre d'affaires par jour</h2>
            <span className="hint">En milliers de FCFA TTC</span>
          </div>
          <div className="table-wrap">
            {jours && jours.length > 0 ? (
              <div className="chart" role="img" aria-label={`Chiffre d'affaires quotidien du ${dates.courte(du)} au ${dates.courte(au)}`}>
                <div className="chart-y num">{[4, 3, 2, 1, 0].map((i) => <span key={i}>{fcfa((max * i) / 4 / 1000)}</span>)}</div>
                <div className="chart-plot">
                  <div className="chart-grid" aria-hidden="true"><div /><div /><div /><div /><div /></div>
                  <div className="chart-bars">
                    {jours.map((j, i) => (
                      <div
                        key={j.jour}
                        className={j.chiffreAffairesTtc <= 0 ? 'zero' : i === jours.length - 1 ? 'last' : undefined}
                        style={{ height: j.chiffreAffairesTtc > 0 ? `${Math.max(1, (j.chiffreAffairesTtc / max) * 100)}%` : undefined }}
                        title={`${dates.courte(j.jour)} : ${fcfa(j.chiffreAffairesTtc)} FCFA · ${j.nombreVentes} vente(s)`}
                      />
                    ))}
                  </div>
                </div>
                <div />
                <div className="chart-x num">
                  {jours.map((j, i) => <span key={j.jour}>{i % etiquetteTous === 0 ? Number(j.jour.slice(8)) : ''}</span>)}
                </div>
              </div>
            ) : (
              <Vide icone="rapports" titre="Aucune donnée sur la période" />
            )}
          </div>
        </section>

        <div className="kpis" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 24 }}>
          <section className="card card-body" aria-labelledby="t-top">
            <h2 id="t-top" className="card-title" style={{ marginBottom: 8 }}>Articles et services les plus vendus</h2>
            {top && top.length > 0 ? (
              <table className="table num" style={{ margin: '0 -16px', width: 'calc(100% + 32px)' }}>
                <thead><tr><th>Article</th><th className="r">Qté</th><th className="r">CA HT</th></tr></thead>
                <tbody>
                  {top.map((a, i) => (
                    <tr key={i}>
                      <td><div>{a.designation}</div><div className="cell-sub">{NATURE[a.nature] ?? a.nature}</div></td>
                      <td className="r">{a.quantite}</td>
                      <td className="r">{fcfa(a.montantHt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            ) : <p className="hint">Aucune vente sur la période.</p>}
          </section>

          <section className="card card-body" aria-labelledby="t-modes" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <h2 id="t-modes" className="card-title">Encaissements par mode</h2>
            {modes && modes.length > 0 ? modes.map((m) => {
              const pct = totalModes ? Math.round((m.montant / totalModes) * 100) : 0
              return (
                <div key={m.mode} style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                  <div className="num" style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
                    <span style={{ fontWeight: 500 }}>{libelles.mode[m.mode]}</span>
                    <span style={{ color: 'var(--ink-2)' }}>{fcfa(m.montant)} · {pct} %</span>
                  </div>
                  <div className="bar-track"><div className="bar-fill" style={{ width: `${pct}%` }} /></div>
                </div>
              )
            }) : <p className="hint">Aucun encaissement sur la période.</p>}

            {activites && totalActivites > 0 && (
              <div style={{ marginTop: 6, paddingTop: 14, borderTop: '1px solid var(--border-soft)', display: 'flex', flexDirection: 'column', gap: 10 }}>
                <span style={{ fontSize: 13, fontWeight: 600 }}>Par activité (HT)</span>
                <div style={{ display: 'flex', height: 10, borderRadius: 5, overflow: 'hidden', gap: 2 }}>
                  {activites.filter((a) => a.montantHt > 0).map((a, i) => (
                    <div key={a.activite} style={{ width: `${(a.montantHt / totalActivites) * 100}%`, background: ['#1E3A5F', '#7C93B2', '#C4C8C2'][i] }} />
                  ))}
                </div>
                <div className="num" style={{ display: 'flex', flexWrap: 'wrap', gap: 16, fontSize: 13, color: 'var(--ink-2)' }}>
                  {activites.filter((a) => a.montantHt > 0).map((a, i) => (
                    <span key={a.activite} style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                      <span style={{ width: 10, height: 10, borderRadius: 2, background: ['#1E3A5F', '#7C93B2', '#C4C8C2'][i] }} />
                      {ACTIVITE[a.activite]} {Math.round((a.montantHt / totalActivites) * 100)} %
                    </span>
                  ))}
                </div>
              </div>
            )}
          </section>

          <section className="card card-body" aria-labelledby="t-vendeurs">
            <h2 id="t-vendeurs" className="card-title" style={{ marginBottom: 8 }}>Ventes par vendeur</h2>
            {vendeurs && vendeurs.length > 0 ? (
              <table className="table num" style={{ margin: '0 -16px', width: 'calc(100% + 32px)' }}>
                <thead><tr><th>Vendeur</th><th className="r">Ventes</th><th className="r">CA TTC</th></tr></thead>
                <tbody>
                  {vendeurs.map((v) => <tr key={v.utilisateurId}><td>{v.nom}</td><td className="r">{v.nombreVentes}</td><td className="r">{fcfa(v.chiffreAffairesTtc)}</td></tr>)}
                </tbody>
              </table>
            ) : <p className="hint">Aucune vente sur la période.</p>}
          </section>
        </div>
      </div>
    </>
  )
}
