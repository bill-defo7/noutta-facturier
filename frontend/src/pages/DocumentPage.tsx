import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { api, ouvrirPdf, telecharger } from '../lib/api'
import { apresVente, useDocument } from '../lib/queries'
import { dates, fcfa, libelles, taux } from '../lib/format'
import type { DocumentDetail, ModePaiement } from '../lib/types'
import { useSession } from '../auth/session'
import { Bouton, Champ, Confirmation, EnTetePage, Fenetre, PastillePaiement, Vide } from '../components/ui'
import { Icone } from '../components/Icone'
import { useToast } from '../components/toasts'

export function DocumentPage() {
  const id = Number(useParams().id)
  const { data: doc, isLoading, error } = useDocument(id)
  const { estGerant } = useSession()
  const qc = useQueryClient()
  const toast = useToast()
  const navigate = useNavigate()
  const [pdfUrl, setPdfUrl] = useState<string | null>(null)
  const [paiementOuvert, setPaiementOuvert] = useState(false)
  const [avoirOuvert, setAvoirOuvert] = useState(false)
  const [suppression, setSuppression] = useState(false)
  const [action, setAction] = useState<string | null>(null)

  // Aperçu : le PDF généré par le serveur, identique à ce qui sera imprimé
  useEffect(() => {
    if (!doc) return
    let url: string | null = null
    let annule = false
    api.blob(`/documents/${doc.id}/pdf`).then((b) => {
      if (annule) return
      url = URL.createObjectURL(b)
      setPdfUrl(url)
    }).catch(() => setPdfUrl(null))
    return () => {
      annule = true
      if (url) URL.revokeObjectURL(url)
    }
  }, [doc])

  async function rafraichir() {
    await Promise.all(apresVente.map((queryKey) => qc.invalidateQueries({ queryKey })))
  }

  async function executer(nom: string, fn: () => Promise<void>) {
    setAction(nom)
    try {
      await fn()
    } catch (e) {
      toast.erreur(e)
    } finally {
      setAction(null)
    }
  }

  if (isLoading) return <><EnTetePage titre="Chargement…" /><div className="page-body"><div className="card card-body"><div className="skeleton" style={{ width: '40%' }} /></div></div></>
  if (error || !doc) {
    return (
      <>
        <EnTetePage titre="Document introuvable" />
        <div className="page-body"><div className="card"><Vide icone="alerte" titre="Ce document n'existe pas ou n'est plus accessible."><Link to="/documents">Retour à la liste</Link></Vide></div></div>
      </>
    )
  }

  const brouillon = doc.statut === 'BROUILLON'
  const vente = doc.type === 'FACTURE' || doc.type === 'RECU'
  const titre = `${libelles.type[doc.type]} ${doc.numero ? `N° ${doc.numero}` : '(brouillon)'}`
  const nomPdf = `${doc.type.toLowerCase()}_${(doc.numero ?? `brouillon-${doc.id}`).replace(/\//g, '-')}.pdf`

  return (
    <>
      <EnTetePage
        avant={<nav className="breadcrumb" aria-label="Fil d'Ariane"><Link to="/documents">Factures et reçus</Link> / Détail</nav>}
        titre={<span style={{ display: 'inline-flex', flexWrap: 'wrap', alignItems: 'center', gap: 12 }}><span className="num">{titre}</span><PastillePaiement statut={doc.statutPaiement} statutDoc={doc.statut} /></span>}
        actions={
          <>
            <button type="button" className="btn" onClick={() => executer('pdf', () => telecharger(`/documents/${doc.id}/pdf`, nomPdf, { telecharger: true }))}>
              <Icone nom="telecharger" />Télécharger le PDF
            </button>
            <button type="button" className="btn" onClick={() => executer('imprimer', () => ouvrirPdf(`/documents/${doc.id}/pdf`))}>
              <Icone nom="imprimante" />Imprimer
            </button>
            {brouillon && (
              <Bouton className="btn primary" enCours={action === 'valider'} onClick={() => executer('valider', async () => {
                const d = await api.post<DocumentDetail>(`/documents/${doc.id}/valider`)
                await rafraichir()
                toast.succes(`${libelles.type[d.type]} ${d.numero} validé(e).`)
              })}>Valider le document</Bouton>
            )}
            {vente && !brouillon && doc.resteAPayer > 0 && (
              <button type="button" className="btn primary" onClick={() => setPaiementOuvert(true)}>Enregistrer un paiement</button>
            )}
          </>
        }
      />

      <div className="page-body">
        <div className="split">
          <div className="grow">
            <div className="pdf-zone">
              {pdfUrl ? <iframe src={pdfUrl} title={`Aperçu ${titre}`} /> : <div className="skeleton" style={{ flex: 1, height: 'auto' }} />}
            </div>
          </div>

          <aside className="side">
            <section className="card card-body" aria-labelledby="t-resume" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <h2 id="t-resume" className="card-title">Résumé</h2>
              <dl className="totals" style={{ fontSize: 14, rowGap: 10 }}>
                <dt>Client</dt><dd style={{ fontWeight: 500 }}>{doc.clientNom ?? '—'}</dd>
                <dt>Date</dt><dd>{dates.courte(doc.date)}</dd>
                <dt>Établi par</dt><dd>{doc.validePar ?? doc.creePar}</dd>
                {doc.documentOrigineNumero && (
                  <><dt>Document d'origine</dt><dd><Link to={`/documents/${doc.documentOrigineId}`}>{doc.documentOrigineNumero}</Link></dd></>
                )}
                <dt>Total HT</dt><dd>{fcfa(doc.totalHt)}</dd>
                {doc.montantTva > 0 && <><dt>TVA {taux(doc.tauxTva)} %</dt><dd>{fcfa(doc.montantTva)}</dd></>}
                <dt>Total TTC</dt><dd>{fcfa(doc.totalTtc)}</dd>
                {doc.appliqueAcompteIr && <><dt>Acompte IR retenu</dt><dd>{fcfa(doc.montantAcompteIr)}</dd></>}
                {vente && !brouillon && (
                  <>
                    <dt>Déjà payé</dt><dd>{fcfa(doc.montantPaye)}</dd>
                    {doc.montantAvoirs > 0 && <><dt>Avoirs</dt><dd>− {fcfa(doc.montantAvoirs)}</dd></>}
                    <dt className="grand">Reste à payer</dt>
                    <dd className="grand" style={{ fontSize: 18 }}>{fcfa(doc.resteAPayer)} FCFA</dd>
                  </>
                )}
                {(!vente || brouillon) && <><dt className="grand">Net à payer</dt><dd className="grand" style={{ fontSize: 18 }}>{fcfa(doc.netAPayer)} FCFA</dd></>}
              </dl>
              {doc.motif && <p className="hint">Motif : {doc.motif}</p>}
            </section>

            {(doc.paiements.length > 0 || doc.avoirs.length > 0 || !brouillon) && (
              <section className="card card-body" aria-labelledby="t-hist" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                <h2 id="t-hist" className="card-title">Historique</h2>
                <ol className="timeline">
                  {[...doc.paiements].reverse().map((p) => (
                    <li key={`p${p.id}`}>
                      <span className="dot" style={{ background: 'var(--ok)' }} />
                      <div>
                        <div style={{ fontWeight: 500 }}>Paiement {libelles.mode[p.mode]} · <span className="num">{fcfa(p.montant)}</span></div>
                        <div className="muted num">{dates.heure(p.date)}{p.reference ? ` · réf. ${p.reference}` : ''}{p.montantRecu ? ` · rendu ${fcfa(p.monnaieRendue)}` : ''}</div>
                      </div>
                    </li>
                  ))}
                  {doc.avoirs.map((a) => (
                    <li key={`a${a.id}`}>
                      <span className="dot" style={{ background: 'var(--warn)' }} />
                      <div>
                        <div style={{ fontWeight: 500 }}><Link to={`/documents/${a.id}`}>Avoir {a.numero}</Link> · <span className="num">− {fcfa(a.netAPayer)}</span></div>
                        <div className="muted num">{dates.courte(a.date)}</div>
                      </div>
                    </li>
                  ))}
                  {!brouillon && (
                    <li>
                      <span className="dot" />
                      <div>
                        <div style={{ fontWeight: 500 }}>Document validé</div>
                        <div className="muted num">{dates.heure(doc.valideLe)} · {doc.validePar}</div>
                      </div>
                    </li>
                  )}
                  <li>
                    <span className="dot soft" />
                    <div>
                      <div style={{ fontWeight: 500 }}>Créé</div>
                      <div className="muted num">{dates.heure(doc.creeLe)} · {doc.creePar}</div>
                    </div>
                  </li>
                </ol>
              </section>
            )}

            <section className="card card-body" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {doc.type === 'PROFORMA' && !brouillon && (
                <Bouton className="btn" style={{ justifyContent: 'flex-start' }} enCours={action === 'convertir'} onClick={() => executer('convertir', async () => {
                  const f = await api.post<DocumentDetail>(`/documents/${doc.id}/convertir-en-facture`)
                  await rafraichir()
                  toast.succes('Facture créée en brouillon à partir de la pro forma. Vérifiez puis validez.')
                  navigate(`/documents/${f.id}`)
                })}>
                  <Icone nom="factures" />Convertir en facture
                </Bouton>
              )}
              {doc.type !== 'AVOIR' && (
                <Bouton className="btn" style={{ justifyContent: 'flex-start' }} enCours={action === 'dupliquer'} onClick={() => executer('dupliquer', async () => {
                  const d = await api.post<DocumentDetail>(`/documents/${doc.id}/dupliquer`)
                  await rafraichir()
                  toast.succes('Copie créée en brouillon, aux prix actuels.')
                  navigate(`/documents/${d.id}`)
                })}>
                  <Icone nom="copier" />Dupliquer
                </Bouton>
              )}
              {vente && !brouillon && estGerant && (
                <button type="button" className="btn" style={{ justifyContent: 'flex-start' }} onClick={() => setAvoirOuvert(true)}>
                  <Icone nom="retour" />Créer un avoir
                </button>
              )}
              {brouillon && (
                <button type="button" className="btn danger" style={{ justifyContent: 'flex-start' }} onClick={() => setSuppression(true)}>
                  <Icone nom="corbeille" />Supprimer le brouillon
                </button>
              )}
              <p className="hint" style={{ marginTop: 4 }}>
                {brouillon
                  ? 'Un brouillon n\'a pas de numéro et ne compte pas dans les ventes tant qu\'il n\'est pas validé.'
                  : 'Un document validé ne peut plus être modifié. Pour le corriger, créez un avoir puis un nouveau document.'}
              </p>
            </section>
          </aside>
        </div>
      </div>

      <FenetrePaiement doc={doc} ouverte={paiementOuvert} onFermer={() => setPaiementOuvert(false)} onFait={rafraichir} />
      {estGerant && <FenetreAvoir doc={doc} ouverte={avoirOuvert} onFermer={() => setAvoirOuvert(false)} onFait={async (a) => { await rafraichir(); navigate(`/documents/${a.id}`) }} />}
      <Confirmation
        ouverte={suppression}
        titre="Supprimer le brouillon ?"
        message="Ce brouillon sera définitivement supprimé. Aucun numéro n'est perdu."
        libelleOk="Supprimer"
        danger
        enCours={action === 'supprimer'}
        onAnnuler={() => setSuppression(false)}
        onOk={() => executer('supprimer', async () => {
          await api.delete(`/documents/${doc.id}`)
          await rafraichir()
          toast.succes('Brouillon supprimé.')
          navigate('/documents')
        })}
      />
    </>
  )
}

// ------------------------------------------------------------------ paiement

const MODES: ModePaiement[] = ['ESPECES', 'MTN_MOMO', 'ORANGE_MONEY', 'CHEQUE', 'VIREMENT']

function FenetrePaiement({ doc, ouverte, onFermer, onFait }: { doc: DocumentDetail; ouverte: boolean; onFermer: () => void; onFait: () => Promise<void> }) {
  const toast = useToast()
  const [mode, setMode] = useState<ModePaiement>('ESPECES')
  const [montant, setMontant] = useState('')
  const [reference, setReference] = useState('')
  const [banque, setBanque] = useState('')
  const [compte, setCompte] = useState('')
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    if (ouverte) {
      setMontant(String(doc.resteAPayer))
      setReference('')
      setBanque('')
      setCompte('')
    }
  }, [ouverte, doc.resteAPayer])

  const valeur = Number(montant.replace(/\s/g, '')) || 0
  const trop = valeur > doc.resteAPayer

  async function enregistrer() {
    setEnCours(true)
    try {
      await api.post(`/documents/${doc.id}/paiements`, {
        mode,
        montant: valeur,
        reference: reference.trim() || null,
        banque: mode === 'VIREMENT' || mode === 'CHEQUE' ? banque.trim() || null : null,
        numeroCompte: mode === 'VIREMENT' ? compte.trim() || null : null,
      })
      await onFait()
      toast.succes(`Paiement de ${fcfa(valeur)} FCFA enregistré.`)
      onFermer()
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <Fenetre
      ouverte={ouverte}
      titre={`Paiement — ${doc.numero}`}
      onFermer={onFermer}
      pied={
        <>
          <button type="button" className="btn" onClick={onFermer}>Annuler</button>
          <Bouton className="btn primary" enCours={enCours} disabled={valeur <= 0 || trop} onClick={enregistrer}>Enregistrer le paiement</Bouton>
        </>
      }
    >
      <div className="alert info num">Reste à payer : <strong>{fcfa(doc.resteAPayer)} FCFA</strong></div>
      <div className="field">
        <span>Mode de paiement</span>
        <div className="pay-grid" role="radiogroup" aria-label="Mode de paiement">
          {MODES.map((m) => (
            <button key={m} type="button" role="radio" className="pay-btn" aria-checked={mode === m} onClick={() => setMode(m)}>{libelles.mode[m]}</button>
          ))}
        </div>
      </div>
      <Champ label="Montant (FCFA)" hint="Un paiement partiel est possible" erreur={trop ? 'Supérieur au reste à payer' : undefined}>
        <input className="input num" inputMode="numeric" aria-invalid={trop} value={montant} onChange={(e) => setMontant(e.target.value.replace(/[^\d\s]/g, ''))} />
      </Champ>
      {mode !== 'ESPECES' && (
        <Champ label={mode === 'CHEQUE' ? 'N° de chèque' : 'Référence de la transaction'}>
          <input className="input" value={reference} onChange={(e) => setReference(e.target.value)} maxLength={80} />
        </Champ>
      )}
      {(mode === 'VIREMENT' || mode === 'CHEQUE') && (
        <div className="form-grid">
          <Champ label="Banque"><input className="input" value={banque} onChange={(e) => setBanque(e.target.value)} maxLength={80} /></Champ>
          {mode === 'VIREMENT' && <Champ label="N° de compte"><input className="input" value={compte} onChange={(e) => setCompte(e.target.value)} maxLength={60} /></Champ>}
        </div>
      )}
    </Fenetre>
  )
}

// --------------------------------------------------------------------- avoir

function FenetreAvoir({ doc, ouverte, onFermer, onFait }: { doc: DocumentDetail; ouverte: boolean; onFermer: () => void; onFait: (a: DocumentDetail) => Promise<void> }) {
  const toast = useToast()
  const [motif, setMotif] = useState('')
  const [quantites, setQuantites] = useState<Record<number, string>>({})
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    if (ouverte) {
      setMotif('')
      setQuantites({})
    }
  }, [ouverte])

  const lignes = doc.lignes
    .map((l) => ({ ligneOrigineId: l.id, quantite: Number(quantites[l.id] || 0) }))
    .filter((l) => l.quantite > 0)
  const montantHt = doc.lignes.reduce((s, l) => s + (Number(quantites[l.id] || 0) * l.prixUnitaireHt), 0)

  async function emettre(total: boolean) {
    setEnCours(true)
    try {
      const a = await api.post<DocumentDetail>(`/documents/${doc.id}/avoirs`, { motif: motif.trim(), lignes: total ? [] : lignes })
      toast.succes(`Avoir ${a.numero} émis. Les articles sont revenus en stock.`)
      onFermer()
      await onFait(a)
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  const motifOk = motif.trim().length >= 3

  return (
    <Fenetre
      large
      ouverte={ouverte}
      titre={`Avoir sur ${doc.numero}`}
      onFermer={onFermer}
      pied={
        <>
          <button type="button" className="btn" onClick={onFermer}>Annuler</button>
          <Bouton className="btn" enCours={enCours} disabled={!motifOk} onClick={() => emettre(true)}>Tout reprendre</Bouton>
          <Bouton className="btn primary" enCours={enCours} disabled={!motifOk || lignes.length === 0} onClick={() => emettre(false)}>
            Émettre l'avoir ({fcfa(montantHt)} HT)
          </Bouton>
        </>
      }
    >
      <p className="hint" style={{ fontSize: 13 }}>
        Indiquez les quantités rendues. Les articles reviennent en stock et le reste à payer du document est réduit d'autant.
      </p>
      <Champ label="Motif (obligatoire)">
        <input className="input" value={motif} onChange={(e) => setMotif(e.target.value)} placeholder="Ex. : article défectueux retourné" maxLength={300} />
      </Champ>
      <div className="table-wrap" style={{ border: '1px solid var(--border)', borderRadius: 8 }}>
        <table className="table">
          <thead><tr><th>Désignation</th><th className="r">Vendu</th><th className="r">P.U. HT</th><th className="r" style={{ width: 120 }}>Quantité rendue</th></tr></thead>
          <tbody>
            {doc.lignes.map((l) => (
              <tr key={l.id}>
                <td>{l.designation}</td>
                <td className="r num">{l.quantite}</td>
                <td className="r num">{fcfa(l.prixUnitaireHt)}</td>
                <td className="r">
                  <input
                    className="input num"
                    style={{ height: 34, textAlign: 'right' }}
                    inputMode="numeric"
                    aria-label={`Quantité rendue ${l.designation}`}
                    value={quantites[l.id] ?? ''}
                    placeholder="0"
                    onChange={(e) => {
                      const v = e.target.value.replace(/\D/g, '')
                      setQuantites((q) => ({ ...q, [l.id]: v === '' ? '' : String(Math.min(Number(v), l.quantite)) }))
                    }}
                  />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Fenetre>
  )
}
