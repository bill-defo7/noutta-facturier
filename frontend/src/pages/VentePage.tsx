import { useEffect, useMemo, useRef, useState, type RefObject } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { afficherPdfDans, api, preparerFenetre } from '../lib/api'
import { apresVente, useArticles, useCategories, useNumerotation, useParametres, useTarifs } from '../lib/queries'
import { useDiffere, useStockageLocal } from '../lib/hooks'
import { calculerTotaux } from '../lib/calcul'
import { dates, fcfa, libelles, taux } from '../lib/format'
import type { Article, Client, Couleur, DemandeDocument, DemandePaiement, DocumentDetail, Format, LigneCalculee, ModePaiement, Tarif } from '../lib/types'
import { Bouton, Champ, EnTetePage, Fenetre, LignesChargement, PastilleStock, Recherche, Segmente, Vide } from '../components/ui'
import { Icone } from '../components/Icone'
import { ClientPicker } from '../components/ClientPicker'
import { useToast } from '../components/toasts'

type Mode = 'RECU' | 'FACTURE' | 'PROFORMA'
type ModeChoisi = ModePaiement | 'CREDIT'

interface LignePanier {
  cle: string
  articleId?: number
  tarifImpressionId?: number
  reference: string | null
  designation: string
  prixUnitaireHt: number
  quantite: number
  stock?: number
}

interface VenteEnAttente {
  id: number
  date: string
  mode: Mode
  client: Client | null
  lignes: LignePanier[]
}

const MODES_PAIEMENT: { valeur: ModeChoisi; libelle: string }[] = [
  { valeur: 'ESPECES', libelle: 'Espèces' },
  { valeur: 'MTN_MOMO', libelle: 'MTN MoMo' },
  { valeur: 'ORANGE_MONEY', libelle: 'Orange Money' },
  { valeur: 'CHEQUE', libelle: 'Chèque' },
  { valeur: 'VIREMENT', libelle: 'Virement' },
  { valeur: 'CREDIT', libelle: 'Payer plus tard' },
]

export function VentePage() {
  const qc = useQueryClient()
  const toast = useToast()
  const { data: parametres } = useParametres()
  const { data: numerotation } = useNumerotation()

  const [mode, setMode] = useState<Mode>('RECU')
  const [panier, setPanier] = useState<LignePanier[]>([])
  const [client, setClient] = useState<Client | null>(null)
  const [objet, setObjet] = useState('')
  const [irForce, setIrForce] = useState<boolean | null>(null)
  const [modePaiement, setModePaiement] = useState<ModeChoisi>('ESPECES')
  const [recu, setRecu] = useState('')
  const [reference, setReference] = useState('')
  const [enCours, setEnCours] = useState(false)
  const [attente, setAttente] = useStockageLocal<VenteEnAttente[]>('noutta.ventesEnAttente', [])
  const [voirAttente, setVoirAttente] = useState(false)
  const rechercheRef = useRef<HTMLInputElement>(null)

  // ---------------------------------------------------------------- totaux
  const tauxTva = parametres?.tvaActive ? parametres.tauxTva : 0
  const tauxIr = parametres?.tauxAcompteIr ?? 0
  const irPossible = mode !== 'RECU'
  const appliquerIr = irPossible && (irForce ?? client?.retientAcompteIr ?? false)
  const totaux = useMemo(
    () => calculerTotaux(panier.map((l) => l.quantite * l.prixUnitaireHt), tauxTva, tauxIr, appliquerIr),
    [panier, tauxTva, tauxIr, appliquerIr],
  )
  const montantRecu = Number(recu.replace(/\s/g, '')) || 0
  const rendu = montantRecu - totaux.netAPayer
  const avecPaiement = mode !== 'PROFORMA' && modePaiement !== 'CREDIT'
  const especesInsuffisantes = avecPaiement && modePaiement === 'ESPECES' && recu !== '' && rendu < 0

  // Un reçu se paie au comptoir ; une facture est souvent réglée plus tard
  useEffect(() => {
    setModePaiement(mode === 'RECU' ? 'ESPECES' : 'CREDIT')
    setIrForce(null)
  }, [mode])

  // ------------------------------------------------------------- panier
  function ajouter(l: Omit<LignePanier, 'quantite'>, quantite = 1) {
    setPanier((p) => {
      const existante = p.find((x) => x.cle === l.cle)
      if (existante) return p.map((x) => (x.cle === l.cle ? { ...x, quantite: x.quantite + quantite } : x))
      return [...p, { ...l, quantite }]
    })
  }

  function ajouterArticle(a: Article) {
    const dans = panier.find((x) => x.cle === `a${a.id}`)?.quantite ?? 0
    if (dans + 1 > a.quantiteStock) {
      toast.erreur(new Error(`Stock insuffisant pour « ${a.designation} » (${a.quantiteStock} disponible(s)).`))
      return
    }
    ajouter({ cle: `a${a.id}`, articleId: a.id, reference: a.reference, designation: a.designation, prixUnitaireHt: a.prixHt, stock: a.quantiteStock })
  }

  function ajouterImpression(lignes: LigneCalculee[]) {
    for (const l of lignes) {
      ajouter({ cle: `t${l.tarifImpressionId}`, tarifImpressionId: l.tarifImpressionId, reference: null, designation: l.designation, prixUnitaireHt: l.prixUnitaireHt }, l.quantite)
    }
  }

  function changerQuantite(cle: string, quantite: number) {
    setPanier((p) => p.flatMap((x) => {
      if (x.cle !== cle) return [x]
      if (quantite <= 0) return []
      const q = x.stock !== undefined ? Math.min(quantite, x.stock) : quantite
      return [{ ...x, quantite: q }]
    }))
  }

  function vider() {
    setPanier([])
    setClient(null)
    setObjet('')
    setIrForce(null)
    setRecu('')
    setReference('')
    setModePaiement(mode === 'RECU' ? 'ESPECES' : 'CREDIT')
  }

  function mettreEnAttente() {
    if (!panier.length) return
    setAttente((a) => [...a, { id: Date.now(), date: new Date().toISOString(), mode, client, lignes: panier }])
    vider()
    toast.succes('Vente mise en attente.')
  }

  function reprendre(v: VenteEnAttente) {
    setMode(v.mode)
    setPanier(v.lignes)
    setClient(v.client)
    setAttente((a) => a.filter((x) => x.id !== v.id))
    setVoirAttente(false)
  }

  // ------------------------------------------------------------ validation
  const clientRequis = mode !== 'RECU' && !client
  const peutValider = panier.length > 0 && !clientRequis && !especesInsuffisantes && !enCours

  async function valider() {
    if (!peutValider) return
    setEnCours(true)
    const fenetre = preparerFenetre()
    const document: DemandeDocument = {
      type: mode,
      clientId: client?.id ?? null,
      objet: objet.trim() || null,
      appliquerAcompteIr: irPossible ? appliquerIr : null,
      lignes: panier.map((l) => ({ articleId: l.articleId, tarifImpressionId: l.tarifImpressionId, quantite: l.quantite })),
    }
    try {
      let doc: DocumentDetail
      if (mode === 'PROFORMA') {
        const brouillon = await api.post<DocumentDetail>('/documents', document)
        doc = await api.post<DocumentDetail>(`/documents/${brouillon.id}/valider`)
      } else {
        const paiement: DemandePaiement | null = avecPaiement
          ? {
              mode: modePaiement as ModePaiement,
              montant: totaux.netAPayer,
              montantRecu: modePaiement === 'ESPECES' && recu !== '' ? montantRecu : null,
              reference: reference.trim() || null,
            }
          : null
        doc = await api.post<DocumentDetail>('/ventes', { document, paiement })
      }
      await Promise.all(apresVente.map((queryKey) => qc.invalidateQueries({ queryKey })))
      toast.succes(`${libelles.type[doc.type]} ${doc.numero} enregistré${doc.type === 'FACTURE' || doc.type === 'PROFORMA' ? 'e' : ''}.`)
      vider()
      await afficherPdfDans(fenetre, `/documents/${doc.id}/pdf`)
      rechercheRef.current?.focus()
    } catch (e) {
      fenetre?.close()
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  // Raccourcis clavier : « / » pour chercher un article, F9 pour valider
  const validerRef = useRef(valider)
  useEffect(() => {
    validerRef.current = valider
  })
  useEffect(() => {
    const surTouche = (e: KeyboardEvent) => {
      const cible = e.target as HTMLElement
      const saisie = cible.tagName === 'INPUT' || cible.tagName === 'TEXTAREA' || cible.tagName === 'SELECT'
      if (e.key === '/' && !saisie) {
        e.preventDefault()
        rechercheRef.current?.focus()
      }
      if (e.key === 'F9') {
        e.preventDefault()
        void validerRef.current()
      }
    }
    window.addEventListener('keydown', surTouche)
    return () => window.removeEventListener('keydown', surTouche)
  }, [])

  const numeroPrevu = numerotation ? { RECU: numerotation.recu, FACTURE: numerotation.facture, PROFORMA: numerotation.proforma }[mode] : ''
  const libelleAction = mode === 'RECU'
    ? (avecPaiement ? 'Encaisser et imprimer le reçu' : 'Valider et imprimer le reçu')
    : mode === 'FACTURE' ? 'Valider et imprimer la facture' : 'Valider et imprimer la pro forma'

  return (
    <>
      <EnTetePage
        titre="Nouvelle vente"
        sousTitre={`${dates.longue()} · ${parametres?.ville ?? ''}`}
        actions={
          <>
            <Segmente<Mode>
              label="Type de document"
              valeur={mode}
              onChange={setMode}
              options={[
                { valeur: 'RECU', libelle: 'Reçu simple' },
                { valeur: 'FACTURE', libelle: 'Facture complète' },
                { valeur: 'PROFORMA', libelle: 'Pro forma' },
              ]}
            />
            <button type="button" className="btn" onClick={() => setVoirAttente(true)} disabled={!attente.length}>
              Ventes en attente
              <span className="pill neutral num" style={{ padding: '1px 8px' }}>{attente.length}</span>
            </button>
          </>
        }
      />

      <div className="page-body">
        <div className="split">
          <div className="grow">
            <Catalogue onAjouter={ajouterArticle} rechercheRef={rechercheRef} />
            <CalculImpression onAjouter={ajouterImpression} />
          </div>

          <aside className="side card" aria-labelledby="titre-panier" style={{ gap: 0 }}>
            <div className="card-head">
              <h2 id="titre-panier" className="card-title">Vente en cours</h2>
              <span className="num muted" style={{ fontSize: 12 }}>{numeroPrevu}</span>
            </div>

            <div className="card-body" style={{ display: 'flex', flexDirection: 'column', gap: 12, borderBottom: '1px solid var(--border-soft)' }}>
              <div className="field">
                <span>Client{mode !== 'RECU' && ' (obligatoire)'}</span>
                <ClientPicker client={client} onChange={setClient} obligatoire={mode !== 'RECU'} />
              </div>
              {mode !== 'RECU' && (
                <>
                  <Champ label="Objet (POUR :)">
                    <input className="input" value={objet} placeholder={parametres?.objetParDefaut ?? ''} onChange={(e) => setObjet(e.target.value)} maxLength={200} />
                  </Champ>
                  <label className="check">
                    <input type="checkbox" checked={appliquerIr} onChange={(e) => setIrForce(e.target.checked)} />
                    <span>Appliquer l'acompte IR ({taux(tauxIr)} %)</span>
                  </label>
                </>
              )}
            </div>

            {panier.length === 0 ? (
              <Vide icone="vente" titre="Panier vide">Ajoutez des articles ou un travail d'impression.</Vide>
            ) : (
              <ul style={{ listStyle: 'none', margin: 0, padding: '4px 20px' }}>
                {panier.map((l) => (
                  <li key={l.cle} className="cart-line">
                    <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 6 }}>
                      <span style={{ fontWeight: 500 }}>{l.designation}</span>
                      <div className="qty">
                        <button type="button" aria-label={`Diminuer ${l.designation}`} onClick={() => changerQuantite(l.cle, l.quantite - 1)}>
                          <Icone nom="moins" className="ic-sm" />
                        </button>
                        <input
                          className="num"
                          inputMode="numeric"
                          aria-label={`Quantité ${l.designation}`}
                          value={l.quantite}
                          onChange={(e) => changerQuantite(l.cle, Number(e.target.value.replace(/\D/g, '')) || 0)}
                        />
                        <button type="button" aria-label={`Augmenter ${l.designation}`} disabled={l.stock !== undefined && l.quantite >= l.stock} onClick={() => changerQuantite(l.cle, l.quantite + 1)}>
                          <Icone nom="plus" className="ic-sm" />
                        </button>
                        <span className="num muted" style={{ fontSize: 12 }}>× {fcfa(l.prixUnitaireHt)}</span>
                      </div>
                    </div>
                    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-end', gap: 4 }}>
                      <span className="num" style={{ fontWeight: 600, whiteSpace: 'nowrap' }}>{fcfa(l.quantite * l.prixUnitaireHt)}</span>
                      <button type="button" className="icon-btn" style={{ width: 28, height: 28 }} aria-label={`Retirer ${l.designation}`} onClick={() => changerQuantite(l.cle, 0)}>
                        <Icone nom="corbeille" className="ic-sm" />
                      </button>
                    </div>
                  </li>
                ))}
              </ul>
            )}

            <div className="card-body">
              <dl className="totals">
                <dt>Sous-total HT</dt><dd>{fcfa(totaux.totalHt)}</dd>
                {tauxTva > 0 && <><dt>TVA {taux(tauxTva)} %</dt><dd>{fcfa(totaux.montantTva)}</dd></>}
                {appliquerIr && (
                  <>
                    <dt>Total TTC</dt><dd>{fcfa(totaux.totalTtc)}</dd>
                    <dt>Acompte IR {taux(tauxIr)} %</dt><dd>− {fcfa(totaux.montantAcompteIr)}</dd>
                  </>
                )}
                <dt className="grand">{appliquerIr ? 'Net à payer' : 'Total à payer'}</dt>
                <dd className="grand">{fcfa(totaux.netAPayer)} <span style={{ fontSize: 14, fontWeight: 500 }}>FCFA</span></dd>
              </dl>
            </div>

            {mode !== 'PROFORMA' && (
              <div className="card-body" style={{ paddingTop: 0, display: 'flex', flexDirection: 'column', gap: 12 }}>
                <span style={{ fontSize: 13, fontWeight: 500, color: 'var(--ink-2)' }}>Mode de paiement</span>
                <div className="pay-grid" role="radiogroup" aria-label="Mode de paiement">
                  {MODES_PAIEMENT.map((m) => (
                    <button key={m.valeur} type="button" role="radio" className="pay-btn" aria-checked={modePaiement === m.valeur} onClick={() => setModePaiement(m.valeur)}>
                      {m.libelle}
                    </button>
                  ))}
                </div>
                {modePaiement === 'ESPECES' && (
                  <div className="form-grid" style={{ gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 12 }}>
                    <Champ label="Montant reçu">
                      <input className="input num" inputMode="numeric" placeholder={fcfa(totaux.netAPayer)} value={recu} onChange={(e) => setRecu(e.target.value.replace(/[^\d\s]/g, ''))} />
                    </Champ>
                    <div className="field">
                      <span>Monnaie à rendre</span>
                      <div className={`change-box num${especesInsuffisantes ? ' bad' : ''}`}>
                        {recu === '' ? '—' : especesInsuffisantes ? `Manque ${fcfa(-rendu)}` : fcfa(rendu)}
                      </div>
                    </div>
                  </div>
                )}
                {(modePaiement === 'MTN_MOMO' || modePaiement === 'ORANGE_MONEY' || modePaiement === 'CHEQUE' || modePaiement === 'VIREMENT') && (
                  <Champ label={modePaiement === 'CHEQUE' ? 'N° de chèque' : 'Référence de la transaction'} hint="Facultatif, utile en cas de litige">
                    <input className="input" value={reference} onChange={(e) => setReference(e.target.value)} maxLength={80} />
                  </Champ>
                )}
                {modePaiement === 'CREDIT' && (
                  <div className="alert info">Le document sera enregistré comme non payé. Le paiement pourra être saisi plus tard depuis Factures et reçus.</div>
                )}
              </div>
            )}

            <div className="card-foot" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {clientRequis && panier.length > 0 && <div className="alert warn">Choisissez le client pour établir {mode === 'FACTURE' ? 'la facture' : 'la pro forma'}.</div>}
              <Bouton className="btn primary lg block" enCours={enCours} disabled={!peutValider} onClick={valider} title="Raccourci : F9">
                {!enCours && <Icone nom="imprimante" />}
                {libelleAction}
              </Bouton>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 8 }}>
                <button type="button" className="btn" onClick={mettreEnAttente} disabled={!panier.length}>Mettre en attente</button>
                <button type="button" className="btn danger" onClick={vider} disabled={!panier.length && !client}>Annuler la vente</button>
              </div>
            </div>
          </aside>
        </div>
      </div>

      <Fenetre ouverte={voirAttente} titre="Ventes en attente" onFermer={() => setVoirAttente(false)}>
        {attente.length === 0 ? (
          <Vide titre="Aucune vente en attente" />
        ) : (
          <ul style={{ listStyle: 'none', margin: 0, padding: 0, display: 'flex', flexDirection: 'column', gap: 8 }}>
            {attente.map((v) => {
              const total = v.lignes.reduce((s, l) => s + l.quantite * l.prixUnitaireHt, 0)
              return (
                <li key={v.id} className="selected-box">
                  <div>
                    <div style={{ fontWeight: 600 }}>{libelles.type[v.mode]} · {v.client?.nom ?? 'Client de passage'}</div>
                    <div className="cell-sub num">{dates.heure(v.date)} · {v.lignes.length} ligne(s) · {fcfa(total)} HT</div>
                  </div>
                  <div style={{ display: 'flex', gap: 8 }}>
                    <button type="button" className="btn sm" onClick={() => setAttente((a) => a.filter((x) => x.id !== v.id))}>Supprimer</button>
                    <button type="button" className="btn sm primary" disabled={panier.length > 0} title={panier.length ? 'Terminez ou mettez en attente la vente en cours' : undefined} onClick={() => reprendre(v)}>Reprendre</button>
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </Fenetre>
    </>
  )
}

// =================================================================== catalogue

function Catalogue({ onAjouter, rechercheRef }: { onAjouter: (a: Article) => void; rechercheRef: RefObject<HTMLInputElement | null> }) {
  const [texte, setTexte] = useState('')
  const [categorieId, setCategorieId] = useState<number | undefined>()
  const [page, setPage] = useState(0)
  const q = useDiffere(texte)
  const { data: categories } = useCategories()
  const { data, isLoading } = useArticles({ q, categorieId, page, taille: 8 })

  useEffect(() => setPage(0), [q, categorieId])

  return (
    <section className="card" aria-labelledby="titre-catalogue" style={{ overflow: 'hidden' }}>
      <div className="toolbar" style={{ justifyContent: 'space-between', paddingBottom: 12 }}>
        <h2 id="titre-catalogue" className="card-title">Articles</h2>
        <Recherche label="Rechercher un article" placeholder="Référence ou désignation  ( / )" valeur={texte} onChange={setTexte} inputRef={rechercheRef} />
      </div>
      <div className="chips" role="group" aria-label="Catégories" style={{ padding: '0 20px 16px' }}>
        <button type="button" className="chip" aria-pressed={categorieId === undefined} onClick={() => setCategorieId(undefined)}>Tous</button>
        {categories?.map((c) => (
          <button key={c.id} type="button" className="chip" aria-pressed={categorieId === c.id} onClick={() => setCategorieId(c.id)}>{c.libelle}</button>
        ))}
      </div>
      <div className="table-wrap">
        <table className="table" style={{ minWidth: 600 }}>
          <thead>
            <tr>
              <th>Référence</th>
              <th>Désignation</th>
              <th>Stock</th>
              <th className="r">Prix HT (FCFA)</th>
              <th style={{ width: 56 }}><span className="sr-only">Ajouter</span></th>
            </tr>
          </thead>
          <tbody>
            {isLoading && <LignesChargement colonnes={5} lignes={6} />}
            {data?.contenu.map((a) => (
              <tr key={a.id} className={a.quantiteStock > 0 ? 'clickable' : undefined} onClick={() => a.quantiteStock > 0 && onAjouter(a)}>
                <td className="ref num">{a.reference}</td>
                <td>
                  <div style={{ fontWeight: 500 }}>{a.designation}</div>
                  {a.categorie && <div className="cell-sub">{a.categorie}</div>}
                </td>
                <td><PastilleStock etat={a.etat} quantite={a.quantiteStock} /></td>
                <td className="r num" style={{ fontWeight: 500 }}>{fcfa(a.prixHt)}</td>
                <td style={{ paddingRight: 12 }}>
                  <button
                    type="button"
                    className="icon-btn bordered"
                    aria-label={`Ajouter ${a.designation}`}
                    disabled={a.quantiteStock === 0}
                    onClick={(e) => {
                      e.stopPropagation()
                      onAjouter(a)
                    }}
                  >
                    <Icone nom="plus" />
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {data && data.contenu.length === 0 && <Vide icone="recherche" titre="Aucun article trouvé">Essayez une autre recherche.</Vide>}
      </div>
      {data && data.totalPages > 1 && (
        <div className="pagination">
          <span className="num">{data.totalElements} articles</span>
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="button" className="btn sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Précédent</button>
            <button type="button" className="btn sm" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Suivant</button>
          </div>
        </div>
      )}
    </section>
  )
}

// ============================================================ calcul d'impression

function CalculImpression({ onAjouter }: { onAjouter: (l: LigneCalculee[]) => void }) {
  const toast = useToast()
  const { data: tarifs } = useTarifs()
  const [couleur, setCouleur] = useState<Couleur>('NB')
  const [format, setFormat] = useState<Format>('A4')
  const [rectoVerso, setRectoVerso] = useState(false)
  const [pages, setPages] = useState('1')
  const [exemplaires, setExemplaires] = useState('1')
  const [finitions, setFinitions] = useState<number[]>([])
  const [enCours, setEnCours] = useState(false)

  const impressions = tarifs?.filter((t) => t.categorie === 'IMPRESSION') ?? []
  const listeFinitions = tarifs?.filter((t) => t.categorie === 'FINITION') ?? []
  const formats = [...new Set(impressions.map((t) => t.format).filter((f): f is Format => !!f))]
  const tarif: Tarif | undefined = impressions.find((t) => t.couleur === couleur && t.format === format && t.rectoVerso === rectoVerso)
  const nbPages = Math.max(0, Number(pages) || 0)
  const nbEx = Math.max(0, Number(exemplaires) || 0)
  const totalFinitions = listeFinitions
    .filter((f) => finitions.includes(f.id))
    .reduce((s, f) => s + f.prixUnitaire * (f.unite === 'DOCUMENT' ? nbEx : nbPages * nbEx), 0)
  const total = tarif ? tarif.prixUnitaire * nbPages * nbEx + totalFinitions : 0

  async function ajouter() {
    setEnCours(true)
    try {
      const r = await api.post<{ lignes: LigneCalculee[] }>('/impression/calcul', {
        couleur, format, rectoVerso, pages: nbPages, exemplaires: nbEx, finitionIds: finitions,
      })
      onAjouter(r.lignes)
      setPages('1')
      setExemplaires('1')
      setFinitions([])
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <section className="card card-body" aria-labelledby="titre-impression" style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'baseline', justifyContent: 'space-between', gap: 8 }}>
        <h2 id="titre-impression" className="card-title">Service d'impression</h2>
        <span className="hint">Tarifs définis par le gérant dans Paramètres</span>
      </div>
      <div className="form-grid" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))' }}>
        <div className="field"><span>Impression</span>
          <Segmente<Couleur> label="Impression" valeur={couleur} onChange={setCouleur} options={[{ valeur: 'NB', libelle: 'Noir et blanc' }, { valeur: 'COULEUR', libelle: 'Couleur' }]} />
        </div>
        <div className="field"><span>Format</span>
          <Segmente<Format> label="Format" valeur={format} onChange={setFormat} options={(formats.length ? formats : ['A4' as Format]).map((f) => ({ valeur: f, libelle: f }))} />
        </div>
        <div className="field"><span>Face</span>
          <Segmente<'R' | 'RV'> label="Face" valeur={rectoVerso ? 'RV' : 'R'} onChange={(v) => setRectoVerso(v === 'RV')} options={[{ valeur: 'R', libelle: 'Recto' }, { valeur: 'RV', libelle: 'Recto-verso' }]} />
        </div>
        <Champ label="Nombre de pages">
          <input className="input num" inputMode="numeric" value={pages} onChange={(e) => setPages(e.target.value.replace(/\D/g, ''))} />
        </Champ>
        <Champ label="Exemplaires">
          <input className="input num" inputMode="numeric" value={exemplaires} onChange={(e) => setExemplaires(e.target.value.replace(/\D/g, ''))} />
        </Champ>
        {listeFinitions.length > 0 && (
          <div className="field">
            <span>Finitions</span>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6, paddingTop: 4 }}>
              {listeFinitions.map((f) => (
                <label key={f.id} className="check" style={{ fontSize: 13 }}>
                  <input
                    type="checkbox"
                    checked={finitions.includes(f.id)}
                    onChange={(e) => setFinitions((l) => (e.target.checked ? [...l, f.id] : l.filter((x) => x !== f.id)))}
                  />
                  <span>{f.libelle} <span className="muted num">({fcfa(f.prixUnitaire)})</span></span>
                </label>
              ))}
            </div>
          </div>
        )}
      </div>
      <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: 16, paddingTop: 16, borderTop: '1px solid var(--border-soft)' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 32 }}>
          <div>
            <div className="hint">Prix unitaire</div>
            <div className="num" style={{ fontSize: 15, fontWeight: 500 }}>{tarif ? `${fcfa(tarif.prixUnitaire)} FCFA / page` : 'Aucun tarif'}</div>
          </div>
          <div>
            <div className="hint">Total HT</div>
            <div className="num" style={{ fontSize: 18, fontWeight: 700 }}>{fcfa(total)} FCFA</div>
          </div>
        </div>
        <Bouton className="btn primary" enCours={enCours} disabled={!tarif || nbPages === 0 || nbEx === 0} onClick={ajouter}>
          {!enCours && <Icone nom="plus" />}Ajouter à la vente
        </Bouton>
      </div>
    </section>
  )
}
