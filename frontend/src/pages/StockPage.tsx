import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { api, messageErreur, telecharger } from '../lib/api'
import { useArticles, useCategories, useMouvements, useStatistiquesStock, useTousArticles } from '../lib/queries'
import { useDiffere } from '../lib/hooks'
import { dates, fcfa } from '../lib/format'
import type { Article, Mouvement, RapportImport } from '../lib/types'
import { useSession } from '../auth/session'
import { Bouton, Champ, EnTetePage, Fenetre, LignesChargement, Pagination, PastilleStock, Recherche, Vide } from '../components/ui'
import { Icone } from '../components/Icone'
import { useToast } from '../components/toasts'

const ETATS = [
  { valeur: 'TOUS', libelle: 'Tous' },
  { valeur: 'STOCK_BAS', libelle: 'Stock bas' },
  { valeur: 'RUPTURE', libelle: 'En rupture' },
]

const LIBELLE_MOUVEMENT: Record<Mouvement['type'], string> = {
  ENTREE: 'Entrée',
  SORTIE: 'Vente',
  AJUSTEMENT: 'Inventaire',
  RETOUR: 'Retour (avoir)',
}

export function StockPage() {
  const { estGerant } = useSession()
  const toast = useToast()
  const qc = useQueryClient()
  const [texte, setTexte] = useState('')
  const [etat, setEtat] = useState('TOUS')
  const [page, setPage] = useState(0)
  const q = useDiffere(texte)
  const { data: stats } = useStatistiquesStock()
  const { data, isLoading } = useArticles({ q, etat, page, taille: 15 })
  const { data: mouvements } = useMouvements({ taille: 8 })
  const [edition, setEdition] = useState<Article | null | 'nouveau'>(null)
  const [inventaire, setInventaire] = useState<Article | null>(null)
  const [rapportImport, setRapportImport] = useState<RapportImport | null>(null)
  const [importEnCours, setImportEnCours] = useState(false)
  const fichierRef = useRef<HTMLInputElement>(null)

  useEffect(() => setPage(0), [q, etat])

  async function rafraichir() {
    await Promise.all([qc.invalidateQueries({ queryKey: ['articles'] }), qc.invalidateQueries({ queryKey: ['mouvements'] })])
  }

  async function importer(fichier: File) {
    setImportEnCours(true)
    try {
      const fd = new FormData()
      fd.append('fichier', fichier)
      const r = await api.post<RapportImport>('/articles/import', fd)
      await Promise.all([rafraichir(), qc.invalidateQueries({ queryKey: ['categories'] })])
      setRapportImport(r)
    } catch (e) {
      toast.erreur(e)
    } finally {
      setImportEnCours(false)
      if (fichierRef.current) fichierRef.current.value = ''
    }
  }

  const exporter = (chemin: string, nom: string) => telecharger(chemin, nom).catch(toast.erreur)

  return (
    <>
      <EnTetePage
        titre="Articles et stock"
        sousTitre="Catalogue, quantités et alertes de réapprovisionnement"
        actions={
          <>
            <button type="button" className="btn" onClick={() => exporter('/articles/export', 'stock.xlsx')}><Icone nom="telecharger" />Exporter</button>
            {estGerant && (
              <>
                <input ref={fichierRef} type="file" accept=".xlsx,.xls" hidden onChange={(e) => e.target.files?.[0] && importer(e.target.files[0])} />
                <Bouton className="btn" enCours={importEnCours} onClick={() => fichierRef.current?.click()}>
                  {!importEnCours && <Icone nom="importer" />}Importer depuis Excel
                </Bouton>
                <button type="button" className="btn primary" onClick={() => setEdition('nouveau')}><Icone nom="plus" />Nouvel article</button>
              </>
            )}
          </>
        }
      />
      <div className="page-body">
        <div className="kpis">
          <div className="card kpi"><span className="kpi-label">Articles actifs</span><span className="kpi-value">{stats?.articlesActifs ?? '—'}</span></div>
          <div className="card kpi"><span className="kpi-label">Stock bas</span><span className="kpi-value" style={{ color: 'var(--warn)' }}>{stats?.stockBas ?? '—'}</span></div>
          <div className="card kpi"><span className="kpi-label">En rupture</span><span className="kpi-value" style={{ color: 'var(--err)' }}>{stats?.ruptures ?? '—'}</span></div>
          <div className="card kpi"><span className="kpi-label">Valeur du stock (HT)</span><span className="kpi-value">{fcfa(stats?.valeurStockHt ?? 0)} <small>FCFA</small></span></div>
        </div>

        <div className="split">
          <section className="grow card" style={{ overflow: 'hidden', gap: 0 }} aria-labelledby="t-catalogue">
            <div className="toolbar" style={{ justifyContent: 'space-between', paddingBottom: 12 }}>
              <h2 id="t-catalogue" className="card-title">Catalogue</h2>
              <Recherche label="Rechercher un article" placeholder="Référence ou désignation" valeur={texte} onChange={setTexte} />
            </div>
            <div className="chips" role="group" aria-label="Filtrer par état" style={{ padding: '0 20px 16px' }}>
              {ETATS.map((e) => (
                <button key={e.valeur} type="button" className="chip" aria-pressed={etat === e.valeur} onClick={() => setEtat(e.valeur)}>{e.libelle}</button>
              ))}
            </div>
            <div className="table-wrap">
              <table className="table" style={{ minWidth: 900 }}>
                <thead>
                  <tr>
                    <th>Référence</th><th style={{ minWidth: 240 }}>Désignation</th><th className="r">En stock</th><th className="r">Seuil</th>
                    <th className="r">Prix HT</th><th className="r">Valeur HT</th><th>État</th>
                    {estGerant && <th style={{ width: 108 }}><span className="sr-only">Actions</span></th>}
                  </tr>
                </thead>
                <tbody>
                  {isLoading && <LignesChargement colonnes={estGerant ? 8 : 7} />}
                  {data?.contenu.map((a) => (
                    <tr key={a.id}>
                      <td className="ref num">{a.reference}</td>
                      <td><div style={{ fontWeight: 500 }}>{a.designation}</div>{a.categorie && <div className="cell-sub">{a.categorie}</div>}</td>
                      <td className="r num" style={{ fontWeight: 600 }}>{a.quantiteStock}</td>
                      <td className="r num muted">{a.seuilAlerte}</td>
                      <td className="r num">{fcfa(a.prixHt)}</td>
                      <td className="r num">{fcfa(a.valeurStockHt)}</td>
                      <td><PastilleStock etat={a.etat} /></td>
                      {estGerant && (
                        <td style={{ paddingRight: 12, whiteSpace: 'nowrap' }}>
                          <button type="button" className="icon-btn" aria-label={`Inventaire ${a.designation}`} title="Inventaire (corriger la quantité)" onClick={() => setInventaire(a)}>
                            <Icone nom="boite" />
                          </button>
                          <button type="button" className="icon-btn" aria-label={`Modifier ${a.designation}`} title="Modifier" onClick={() => setEdition(a)}>
                            <Icone nom="crayon" />
                          </button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
              {data && data.contenu.length === 0 && <Vide icone="stock" titre="Aucun article">Modifiez la recherche ou le filtre.</Vide>}
            </div>
            {data && <Pagination page={page} totalPages={data.totalPages} total={data.totalElements} unite="article" onPage={setPage} />}
          </section>

          <div className="side">
            {estGerant && <EntreeMarchandise onFait={rafraichir} />}
            <section className="card card-body" aria-labelledby="t-mvt" style={{ display: 'flex', flexDirection: 'column' }}>
              <h2 id="t-mvt" className="card-title" style={{ marginBottom: 8 }}>Derniers mouvements</h2>
              {mouvements?.contenu.length === 0 && <p className="hint">Aucun mouvement pour l'instant.</p>}
              {mouvements?.contenu.map((m) => (
                <div key={m.id} style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '10px 0', borderTop: '1px solid var(--border-soft)' }}>
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontSize: 13, fontWeight: 500 }}>{m.designation}</div>
                    <div className="cell-sub num">{m.motif ?? LIBELLE_MOUVEMENT[m.type]} · {dates.heure(m.date)}</div>
                  </div>
                  <span className="num" style={{ fontSize: 13, fontWeight: 600, color: m.quantite > 0 ? 'var(--ok)' : 'var(--ink-2)' }}>
                    {m.quantite > 0 ? `+ ${m.quantite}` : `− ${-m.quantite}`}
                  </span>
                </div>
              ))}
            </section>
            {estGerant && (
              <button type="button" className="btn" onClick={() => exporter('/articles/modele-import', 'modele_import_articles.xlsx')}>
                <Icone nom="telecharger" />Modèle Excel d'import
              </button>
            )}
          </div>
        </div>
      </div>

      <ArticleFormulaire article={edition} onFermer={() => setEdition(null)} onFait={rafraichir} />
      <FenetreInventaire article={inventaire} onFermer={() => setInventaire(null)} onFait={rafraichir} />
      <Fenetre ouverte={!!rapportImport} titre="Résultat de l'import" onFermer={() => setRapportImport(null)} pied={<button type="button" className="btn primary" onClick={() => setRapportImport(null)}>Fermer</button>}>
        {rapportImport && (
          <>
            <div className="alert ok">{rapportImport.crees} article(s) créé(s), {rapportImport.misAJour} mis à jour.</div>
            {rapportImport.erreurs.length > 0 && (
              <>
                <div className="alert warn">{rapportImport.erreurs.length} ligne(s) ignorée(s) :</div>
                <ul style={{ margin: 0, paddingLeft: 18, fontSize: 13 }}>
                  {rapportImport.erreurs.map((e) => <li key={e.ligne}>Ligne {e.ligne} : {e.message}</li>)}
                </ul>
              </>
            )}
            <p className="hint">Les quantités des articles existants ne sont pas modifiées par l'import : utilisez une entrée de stock ou l'inventaire.</p>
          </>
        )}
      </Fenetre>
    </>
  )
}

// ------------------------------------------------------------ entrée de stock

function EntreeMarchandise({ onFait }: { onFait: () => Promise<void> }) {
  const toast = useToast()
  const { data: articles } = useTousArticles()
  const [articleId, setArticleId] = useState('')
  const [quantite, setQuantite] = useState('')
  const [fournisseur, setFournisseur] = useState('')
  const [note, setNote] = useState('')
  const [enCours, setEnCours] = useState(false)

  async function soumettre(e: FormEvent) {
    e.preventDefault()
    setEnCours(true)
    try {
      await api.post('/stock/entrees', { articleId: Number(articleId), quantite: Number(quantite), fournisseur, note })
      await onFait()
      const a = articles?.find((x) => x.id === Number(articleId))
      toast.succes(`+${quantite} ${a ? `« ${a.designation} »` : ''} en stock.`)
      setQuantite('')
      setNote('')
    } catch (err) {
      toast.erreur(err)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <form className="card card-body" onSubmit={soumettre} aria-labelledby="t-entree" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      <h2 id="t-entree" className="card-title">Entrée de marchandise</h2>
      <Champ label="Article">
        <select className="input" value={articleId} onChange={(e) => setArticleId(e.target.value)} required>
          <option value="">Choisir un article…</option>
          {articles?.map((a) => <option key={a.id} value={a.id}>{a.designation} ({a.quantiteStock})</option>)}
        </select>
      </Champ>
      <div className="form-grid" style={{ gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 12 }}>
        <Champ label="Quantité reçue">
          <input className="input num" inputMode="numeric" value={quantite} onChange={(e) => setQuantite(e.target.value.replace(/\D/g, ''))} required />
        </Champ>
        <Champ label="Fournisseur">
          <input className="input" value={fournisseur} onChange={(e) => setFournisseur(e.target.value)} maxLength={120} />
        </Champ>
      </div>
      <Champ label="Note" hint="Bon de livraison, observation">
        <input className="input" value={note} onChange={(e) => setNote(e.target.value)} maxLength={200} />
      </Champ>
      <Bouton type="submit" className="btn primary" enCours={enCours} disabled={!articleId || !Number(quantite)}>Enregistrer l'entrée</Bouton>
    </form>
  )
}

// ------------------------------------------------------------------- inventaire

function FenetreInventaire({ article, onFermer, onFait }: { article: Article | null; onFermer: () => void; onFait: () => Promise<void> }) {
  const toast = useToast()
  const [compte, setCompte] = useState('')
  const [motif, setMotif] = useState('')
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    if (article) {
      setCompte(String(article.quantiteStock))
      setMotif('')
    }
  }, [article])

  if (!article) return <Fenetre ouverte={false} titre="" onFermer={onFermer}>{null}</Fenetre>
  const ecart = (Number(compte) || 0) - article.quantiteStock

  async function valider() {
    if (!article) return
    setEnCours(true)
    try {
      await api.post('/stock/ajustements', { articleId: article.id, quantiteComptee: Number(compte), motif: motif || 'Inventaire' })
      await onFait()
      toast.succes('Stock corrigé.')
      onFermer()
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <Fenetre
      ouverte
      titre={`Inventaire — ${article.designation}`}
      onFermer={onFermer}
      pied={
        <>
          <button type="button" className="btn" onClick={onFermer}>Annuler</button>
          <Bouton className="btn primary" enCours={enCours} disabled={compte === '' || ecart === 0} onClick={valider}>Corriger le stock</Bouton>
        </>
      }
    >
      <p className="hint" style={{ fontSize: 13 }}>Saisissez la quantité réellement comptée en rayon. L'écart est enregistré dans l'historique.</p>
      <div className="form-grid">
        <Champ label="Stock enregistré"><input className="input num" value={article.quantiteStock} disabled /></Champ>
        <Champ label="Quantité comptée">
          <input className="input num" inputMode="numeric" autoFocus value={compte} onChange={(e) => setCompte(e.target.value.replace(/\D/g, ''))} />
        </Champ>
      </div>
      {compte !== '' && ecart !== 0 && <div className={`alert ${ecart > 0 ? 'ok' : 'warn'} num`}>Écart : {ecart > 0 ? `+${ecart}` : ecart}</div>}
      <Champ label="Motif"><input className="input" value={motif} placeholder="Inventaire mensuel, casse, perte…" onChange={(e) => setMotif(e.target.value)} maxLength={200} /></Champ>
    </Fenetre>
  )
}

// ---------------------------------------------------------------- fiche article

function ArticleFormulaire({ article, onFermer, onFait }: { article: Article | null | 'nouveau'; onFermer: () => void; onFait: () => Promise<void> }) {
  const toast = useToast()
  const qc = useQueryClient()
  const { data: categories } = useCategories()
  const nouveau = article === 'nouveau'
  const existant = article && article !== 'nouveau' ? article : null
  const [f, setF] = useState({ reference: '', designation: '', categorieId: '', prixHt: '', quantiteInitiale: '', seuilAlerte: '', actif: true })
  const [nouvelleCategorie, setNouvelleCategorie] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    setErreur(null)
    setNouvelleCategorie('')
    if (existant) {
      setF({
        reference: existant.reference, designation: existant.designation, categorieId: existant.categorieId ? String(existant.categorieId) : '',
        prixHt: String(existant.prixHt), quantiteInitiale: '', seuilAlerte: String(existant.seuilAlerte), actif: existant.actif,
      })
    } else if (nouveau) {
      setF({ reference: '', designation: '', categorieId: '', prixHt: '', quantiteInitiale: '0', seuilAlerte: '5', actif: true })
    }
  }, [article]) // eslint-disable-line react-hooks/exhaustive-deps

  async function soumettre(e: FormEvent) {
    e.preventDefault()
    setEnCours(true)
    setErreur(null)
    try {
      let categorieId = f.categorieId ? Number(f.categorieId) : null
      if (f.categorieId === 'nouvelle' && nouvelleCategorie.trim()) {
        const c = await api.post<{ id: number }>('/categories', { libelle: nouvelleCategorie.trim() })
        categorieId = c.id
        await qc.invalidateQueries({ queryKey: ['categories'] })
      }
      const commun = { reference: f.reference, designation: f.designation, categorieId, prixHt: Number(f.prixHt), seuilAlerte: Number(f.seuilAlerte || 0) }
      if (existant) {
        await api.put(`/articles/${existant.id}`, { ...commun, actif: f.actif, version: existant.version })
        toast.succes('Article modifié.')
      } else {
        await api.post('/articles', { ...commun, quantiteInitiale: Number(f.quantiteInitiale || 0) })
        toast.succes(`Article « ${f.designation} » créé.`)
      }
      await onFait()
      onFermer()
    } catch (err) {
      setErreur(messageErreur(err))
    } finally {
      setEnCours(false)
    }
  }

  const maj = (cle: keyof typeof f) => (e: { target: { value: string } }) => setF((p) => ({ ...p, [cle]: e.target.value }))
  const nombre = (cle: keyof typeof f) => (e: { target: { value: string } }) => setF((p) => ({ ...p, [cle]: e.target.value.replace(/\D/g, '') }))

  return (
    <Fenetre
      ouverte={article !== null}
      titre={existant ? 'Modifier l\'article' : 'Nouvel article'}
      onFermer={onFermer}
      pied={
        <>
          <button type="button" className="btn" onClick={onFermer}>Annuler</button>
          <Bouton type="submit" form="form-article" className="btn primary" enCours={enCours} disabled={!f.reference.trim() || !f.designation.trim() || f.prixHt === ''}>
            Enregistrer
          </Bouton>
        </>
      }
    >
      <form id="form-article" onSubmit={soumettre} style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
        {erreur && <div className="alert err" role="alert">{erreur}</div>}
        <div className="form-grid">
          <Champ label="Référence"><input className="input num" value={f.reference} onChange={maj('reference')} maxLength={40} autoFocus required /></Champ>
          <Champ label="Catégorie">
            <select className="input" value={f.categorieId} onChange={maj('categorieId')}>
              <option value="">Sans catégorie</option>
              {categories?.map((c) => <option key={c.id} value={c.id}>{c.libelle}</option>)}
              <option value="nouvelle">+ Nouvelle catégorie…</option>
            </select>
          </Champ>
        </div>
        {f.categorieId === 'nouvelle' && (
          <Champ label="Nom de la nouvelle catégorie"><input className="input" value={nouvelleCategorie} onChange={(e) => setNouvelleCategorie(e.target.value)} maxLength={80} /></Champ>
        )}
        <Champ label="Désignation"><input className="input" value={f.designation} onChange={maj('designation')} maxLength={200} required /></Champ>
        <div className="form-grid">
          <Champ label="Prix unitaire HT (FCFA)"><input className="input num" inputMode="numeric" value={f.prixHt} onChange={nombre('prixHt')} required /></Champ>
          <Champ label="Seuil d'alerte" hint="Alerte quand le stock descend à ce niveau"><input className="input num" inputMode="numeric" value={f.seuilAlerte} onChange={nombre('seuilAlerte')} /></Champ>
          {!existant && <Champ label="Stock initial"><input className="input num" inputMode="numeric" value={f.quantiteInitiale} onChange={nombre('quantiteInitiale')} /></Champ>}
        </div>
        {existant && (
          <label className="check">
            <input type="checkbox" checked={f.actif} onChange={(e) => setF((p) => ({ ...p, actif: e.target.checked }))} />
            <span>Article actif (proposé à la vente)</span>
          </label>
        )}
        {existant && <p className="hint">La quantité en stock se modifie par une entrée de marchandise ou un inventaire.</p>}
      </form>
    </Fenetre>
  )
}
