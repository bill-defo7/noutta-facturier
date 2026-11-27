import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { api, messageErreur } from '../lib/api'
import { cles, useNumerotation, useParametres, useSauvegardes, useTarifs, useUtilisateurs } from '../lib/queries'
import { dates, fcfa, octets } from '../lib/format'
import type { Parametres, ResultatSauvegarde, Role, Tarif, Utilisateur } from '../lib/types'
import { useSession } from '../auth/session'
import { Bouton, Champ, Confirmation, EnTetePage, Fenetre } from '../components/ui'
import { Icone } from '../components/Icone'
import { useToast } from '../components/toasts'

const SECTIONS = [
  { id: 'entreprise', libelle: 'Entreprise' },
  { id: 'taxes', libelle: 'Facturation et taxes' },
  { id: 'tarifs', libelle: "Tarifs d'impression" },
  { id: 'utilisateurs', libelle: 'Utilisateurs' },
  { id: 'sauvegarde', libelle: 'Sauvegarde' },
]

export function ParametresPage() {
  const { data: p } = useParametres()

  // Arrivée par un lien vers une section (#tarifs depuis le menu)
  useEffect(() => {
    const id = window.location.hash.slice(1)
    if (id && p) document.getElementById(id)?.scrollIntoView({ block: 'start' })
  }, [p])

  return (
    <>
      <EnTetePage titre="Paramètres" sousTitre="Réservé au gérant · s'applique à tous les postes" />
      <div className="page-body">
        <div className="split" style={{ gap: 32 }}>
          <nav className="subnav" aria-label="Sections des paramètres">
            {SECTIONS.map((s) => <a key={s.id} href={`#${s.id}`}>{s.libelle}</a>)}
          </nav>
          <div className="settings-col">
            {p ? <FormulaireParametres p={p} /> : <div className="card card-body"><div className="skeleton" style={{ width: '50%' }} /></div>}
            <SectionTarifs />
            <SectionUtilisateurs />
            <SectionSauvegarde />
          </div>
        </div>
      </div>
    </>
  )
}

function Section({ id, titre, description, action, children }: { id: string; titre: string; description: string; action?: ReactNode; children: ReactNode }) {
  return (
    <section id={id} className="card" aria-labelledby={`t-${id}`}>
      <div className="card-head" style={{ alignItems: 'flex-start' }}>
        <div>
          <h2 id={`t-${id}`} className="card-title" style={{ fontSize: 16 }}>{titre}</h2>
          <p className="card-desc">{description}</p>
        </div>
        {action}
      </div>
      {children}
    </section>
  )
}

// ======================================================= entreprise et taxes

function FormulaireParametres({ p }: { p: Parametres }) {
  const qc = useQueryClient()
  const toast = useToast()
  const { data: numeros } = useNumerotation()
  const [f, setF] = useState(p)
  const [enCours, setEnCours] = useState(false)
  const [erreur, setErreur] = useState<string | null>(null)
  const [logoEnCours, setLogoEnCours] = useState(false)
  const [logoVersion, setLogoVersion] = useState(0)
  const fichierRef = useRef<HTMLInputElement>(null)

  useEffect(() => setF(p), [p])

  const modifie = JSON.stringify(f) !== JSON.stringify(p)
  const maj = (cle: keyof Parametres) => (e: { target: { value: string } }) => setF((x) => ({ ...x, [cle]: e.target.value }))
  const majTaux = (cle: 'tauxTva' | 'tauxAcompteIr') => (e: { target: { value: string } }) =>
    setF((x) => ({ ...x, [cle]: e.target.value.replace(',', '.') as unknown as number }))

  async function enregistrer(e: FormEvent) {
    e.preventDefault()
    setEnCours(true)
    setErreur(null)
    try {
      const r = await api.put<Parametres>('/parametres', { ...f, tauxTva: Number(f.tauxTva), tauxAcompteIr: Number(f.tauxAcompteIr) })
      qc.setQueryData(cles.parametres, r)
      await qc.invalidateQueries({ queryKey: cles.numerotation })
      toast.succes('Paramètres enregistrés.')
    } catch (err) {
      setErreur(messageErreur(err))
    } finally {
      setEnCours(false)
    }
  }

  async function envoyerLogo(fichier: File) {
    setLogoEnCours(true)
    try {
      const fd = new FormData()
      fd.append('fichier', fichier)
      await api.put('/parametres/logo', fd)
      await qc.invalidateQueries({ queryKey: cles.parametres })
      setLogoVersion((v) => v + 1)
      toast.succes('Logo enregistré. Il apparaît sur les factures.')
    } catch (err) {
      toast.erreur(err)
    } finally {
      setLogoEnCours(false)
      if (fichierRef.current) fichierRef.current.value = ''
    }
  }

  async function retirerLogo() {
    try {
      await api.delete('/parametres/logo')
      await qc.invalidateQueries({ queryKey: cles.parametres })
    } catch (err) {
      toast.erreur(err)
    }
  }

  const v = (x: string | null) => x ?? ''

  return (
    <form onSubmit={enregistrer} style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
      <Section id="entreprise" titre="Entreprise" description="Ces informations apparaissent en en-tête de chaque facture, pro forma et reçu.">
        <div className="card-body" style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
          <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 16 }}>
            <div className="logo-box">{p.logoPresent ? <img src={`/api/parametres/logo?v=${logoVersion}`} alt="Logo actuel" /> : 'Logo'}</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              <div style={{ display: 'flex', gap: 8 }}>
                <input ref={fichierRef} type="file" accept="image/png,image/jpeg" hidden onChange={(e) => e.target.files?.[0] && envoyerLogo(e.target.files[0])} />
                <Bouton className="btn sm" enCours={logoEnCours} onClick={() => fichierRef.current?.click()}>{p.logoPresent ? 'Changer le logo' : 'Ajouter un logo'}</Bouton>
                {p.logoPresent && <button type="button" className="btn sm danger" onClick={retirerLogo}>Retirer</button>}
              </div>
              <span className="hint">PNG ou JPG, carré, 1 Mo maximum</span>
            </div>
          </div>
          <div className="form-grid">
            <Champ label="Raison sociale"><input className="input" value={f.raisonSociale} onChange={maj('raisonSociale')} required maxLength={150} /></Champ>
            <Champ label="Ville d'émission des factures"><input className="input" value={f.ville} onChange={maj('ville')} required maxLength={80} /></Champ>
          </div>
          <Champ label="Activités"><textarea className="input" value={v(f.activites)} onChange={maj('activites')} maxLength={1000} /></Champ>
          <div className="form-grid">
            <Champ label="Registre de commerce (RC)"><input className="input" value={v(f.rc)} onChange={maj('rc')} maxLength={60} /></Champ>
            <Champ label="NIU"><input className="input" value={v(f.niu)} onChange={maj('niu')} maxLength={40} /></Champ>
            <Champ label="Boîte postale"><input className="input" value={v(f.boitePostale)} onChange={maj('boitePostale')} maxLength={80} /></Champ>
            <Champ label="Email"><input className="input" type="email" value={v(f.email)} onChange={maj('email')} maxLength={120} /></Champ>
            <Champ label="Téléphone principal"><input className="input" value={v(f.telephone1)} onChange={maj('telephone1')} maxLength={40} /></Champ>
            <Champ label="Téléphone secondaire"><input className="input" value={v(f.telephone2)} onChange={maj('telephone2')} maxLength={40} /></Champ>
          </div>
        </div>
      </Section>

      <Section id="taxes" titre="Facturation et taxes" description="Les taux s'appliquent aux nouveaux documents. Les documents déjà validés gardent leurs montants.">
        <div className="card-body" style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
          <div className="form-grid">
            <Champ label="Taux de TVA">
              <div className="input-wrap"><input className="input num" style={{ paddingLeft: 12, paddingRight: 32 }} inputMode="decimal" value={String(f.tauxTva).replace('.', ',')} onChange={majTaux('tauxTva')} disabled={!f.tvaActive} /><span className="input-suffix">%</span></div>
            </Champ>
            <Champ label="Taux de l'acompte IR" hint="Appliqué seulement aux clients qui le retiennent. À confirmer avec le comptable.">
              <div className="input-wrap"><input className="input num" style={{ paddingLeft: 12, paddingRight: 32 }} inputMode="decimal" value={String(f.tauxAcompteIr).replace('.', ',')} onChange={majTaux('tauxAcompteIr')} /><span className="input-suffix">%</span></div>
            </Champ>
          </div>
          <label className="check">
            <input type="checkbox" checked={f.tvaActive} onChange={(e) => setF((x) => ({ ...x, tvaActive: e.target.checked }))} />
            <span>L'entreprise facture la TVA</span>
          </label>

          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <span style={{ fontWeight: 600 }}>Numérotation</span>
            <div className="table-wrap" style={{ border: '1px solid var(--border)', borderRadius: 8 }}>
              <table className="table num" style={{ minWidth: 460 }}>
                <thead><tr><th>Document</th><th>Préfixe</th><th>Prochain numéro</th></tr></thead>
                <tbody>
                  {([
                    ['Facture', 'prefixeFacture', numeros?.facture],
                    ['Reçu', 'prefixeRecu', numeros?.recu],
                    ['Pro forma', 'prefixeProforma', numeros?.proforma],
                    ['Avoir', 'prefixeAvoir', numeros?.avoir],
                  ] as const).map(([libelle, cle, prochain]) => (
                    <tr key={cle}>
                      <td>{libelle}</td>
                      <td style={{ padding: '6px 10px' }}>
                        <input className="cell-input" aria-label={`Préfixe ${libelle}`} value={f[cle]} maxLength={10} onChange={(e) => setF((x) => ({ ...x, [cle]: e.target.value.replace(/[^A-Za-z0-9]/g, '') }))} />
                      </td>
                      <td style={{ fontWeight: 600 }}>{prochain ?? '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <p className="hint">Les numéros se suivent sans trou et repartent à 1 chaque 1er janvier. Le nouveau préfixe s'applique au prochain document.</p>
          </div>

          <div className="field" role="radiogroup" aria-label="Montant écrit en lettres">
            <span>Montant écrit en lettres (« Arrêté la présente facture à la somme de »)</span>
            <div className="form-grid" style={{ marginTop: 4 }}>
              {([['TTC', 'Montant TTC', 'Recommandé : montant total de la facture'], ['NET', 'Net à payer', "Après déduction de l'acompte IR"]] as const).map(([val, titre, desc]) => (
                <label key={val} className="check" style={{ padding: '12px 14px', border: `1px solid ${f.montantLettresBase === val ? 'var(--accent)' : 'var(--border-input)'}`, borderRadius: 8, background: f.montantLettresBase === val ? 'var(--accent-soft-2)' : undefined }}>
                  <input type="radio" name="lettres" checked={f.montantLettresBase === val} onChange={() => setF((x) => ({ ...x, montantLettresBase: val }))} />
                  <span><span style={{ fontWeight: 500 }}>{titre}</span><span className="hint" style={{ display: 'block' }}>{desc}</span></span>
                </label>
              ))}
            </div>
          </div>
          <div className="form-grid">
            <Champ label="Objet par défaut des factures"><input className="input" value={v(f.objetParDefaut)} onChange={maj('objetParDefaut')} maxLength={200} /></Champ>
            <Champ label="Mention en bas de facture"><input className="input" value={v(f.mentionBasPage)} placeholder="Ex. : Marchandises ni reprises ni échangées après 7 jours" onChange={maj('mentionBasPage')} maxLength={300} /></Champ>
          </div>
        </div>
        <div className="card-foot" style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'flex-end', gap: 8 }}>
          {erreur && <div className="alert err" style={{ marginRight: 'auto' }}>{erreur}</div>}
          {modifie && !erreur && <span className="hint" style={{ marginRight: 'auto' }}>Modifications non enregistrées</span>}
          <button type="button" className="btn" disabled={!modifie} onClick={() => setF(p)}>Annuler</button>
          <Bouton type="submit" className="btn primary" enCours={enCours} disabled={!modifie}>Enregistrer les modifications</Bouton>
        </div>
      </Section>
    </form>
  )
}

// ===================================================================== tarifs

function SectionTarifs() {
  const { data: tarifs } = useTarifs()
  const [edition, setEdition] = useState<Tarif | 'nouveau' | null>(null)

  return (
    <Section
      id="tarifs"
      titre="Tarifs d'impression"
      description="Prix utilisés par le calcul d'impression au comptoir. Les valeurs d'origine sont des exemples à remplacer."
      action={<button type="button" className="btn sm" onClick={() => setEdition('nouveau')}><Icone nom="plus" />Ajouter un tarif</button>}
    >
      <div className="table-wrap">
        <table className="table" style={{ minWidth: 600 }}>
          <thead><tr><th style={{ paddingLeft: 20 }}>Libellé</th><th>Type</th><th>Facturé par</th><th className="r">Prix (FCFA)</th><th style={{ width: 60 }}><span className="sr-only">Actions</span></th></tr></thead>
          <tbody>
            {tarifs?.map((t) => (
              <tr key={t.id}>
                <td style={{ paddingLeft: 20, fontWeight: 500 }}>{t.libelle}</td>
                <td className="muted">{t.categorie === 'IMPRESSION' ? `${t.couleur === 'NB' ? 'N/B' : 'Couleur'} · ${t.format} · ${t.rectoVerso ? 'recto-verso' : 'recto'}` : 'Finition'}</td>
                <td className="muted">{{ PAGE: 'page', FEUILLE: 'feuille', DOCUMENT: 'document' }[t.unite]}</td>
                <td className="r num" style={{ fontWeight: 600 }}>{fcfa(t.prixUnitaire)}</td>
                <td style={{ paddingRight: 12 }}>
                  <button type="button" className="icon-btn" aria-label={`Modifier ${t.libelle}`} onClick={() => setEdition(t)}><Icone nom="crayon" /></button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <FenetreTarif tarif={edition} onFermer={() => setEdition(null)} />
    </Section>
  )
}

function FenetreTarif({ tarif, onFermer }: { tarif: Tarif | 'nouveau' | null; onFermer: () => void }) {
  const qc = useQueryClient()
  const toast = useToast()
  const existant = tarif && tarif !== 'nouveau' ? tarif : null
  const [f, setF] = useState({ categorie: 'IMPRESSION', libelle: '', couleur: 'NB', format: 'A4', rectoVerso: false, prixUnitaire: '', unite: 'PAGE', ordre: 0 })
  const [enCours, setEnCours] = useState(false)
  const [suppression, setSuppression] = useState(false)

  useEffect(() => {
    if (existant) {
      setF({
        categorie: existant.categorie, libelle: existant.libelle, couleur: existant.couleur ?? 'NB', format: existant.format ?? 'A4',
        rectoVerso: existant.rectoVerso ?? false, prixUnitaire: String(existant.prixUnitaire), unite: existant.unite, ordre: existant.ordre,
      })
    } else if (tarif === 'nouveau') {
      setF({ categorie: 'IMPRESSION', libelle: '', couleur: 'NB', format: 'A4', rectoVerso: false, prixUnitaire: '', unite: 'PAGE', ordre: 100 })
    }
  }, [tarif]) // eslint-disable-line react-hooks/exhaustive-deps

  const impression = f.categorie === 'IMPRESSION'
  const libelleAuto = `Impression ${f.couleur === 'NB' ? 'N/B' : 'couleur'} ${f.format} ${f.rectoVerso ? 'recto-verso' : 'recto'}`

  async function enregistrer() {
    setEnCours(true)
    try {
      const corps = { ...f, libelle: f.libelle.trim() || (impression ? libelleAuto : ''), prixUnitaire: Number(f.prixUnitaire), unite: impression ? 'PAGE' : f.unite }
      if (existant) await api.put(`/impression/tarifs/${existant.id}`, corps)
      else await api.post('/impression/tarifs', corps)
      await qc.invalidateQueries({ queryKey: cles.tarifs })
      toast.succes('Tarif enregistré.')
      onFermer()
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  async function supprimer() {
    if (!existant) return
    try {
      await api.delete(`/impression/tarifs/${existant.id}`)
      await qc.invalidateQueries({ queryKey: cles.tarifs })
      toast.succes('Tarif retiré.')
      setSuppression(false)
      onFermer()
    } catch (e) {
      toast.erreur(e)
    }
  }

  return (
    <>
      <Fenetre
        ouverte={tarif !== null && !suppression}
        titre={existant ? 'Modifier le tarif' : 'Nouveau tarif'}
        onFermer={onFermer}
        pied={
          <>
            {existant && <button type="button" className="btn danger" style={{ marginRight: 'auto' }} onClick={() => setSuppression(true)}>Retirer</button>}
            <button type="button" className="btn" onClick={onFermer}>Annuler</button>
            <Bouton className="btn primary" enCours={enCours} disabled={f.prixUnitaire === '' || (!impression && !f.libelle.trim())} onClick={enregistrer}>Enregistrer</Bouton>
          </>
        }
      >
        {!existant && (
          <Champ label="Type">
            <select className="input" value={f.categorie} onChange={(e) => setF((x) => ({ ...x, categorie: e.target.value }))}>
              <option value="IMPRESSION">Impression (prix par page)</option>
              <option value="FINITION">Finition (reliure, plastification…)</option>
            </select>
          </Champ>
        )}
        {impression ? (
          <div className="form-grid">
            <Champ label="Couleur"><select className="input" value={f.couleur} onChange={(e) => setF((x) => ({ ...x, couleur: e.target.value }))}><option value="NB">Noir et blanc</option><option value="COULEUR">Couleur</option></select></Champ>
            <Champ label="Format"><select className="input" value={f.format} onChange={(e) => setF((x) => ({ ...x, format: e.target.value }))}><option>A5</option><option>A4</option><option>A3</option></select></Champ>
            <Champ label="Face"><select className="input" value={f.rectoVerso ? 'RV' : 'R'} onChange={(e) => setF((x) => ({ ...x, rectoVerso: e.target.value === 'RV' }))}><option value="R">Recto</option><option value="RV">Recto-verso</option></select></Champ>
          </div>
        ) : (
          <Champ label="Facturé par">
            <select className="input" value={f.unite} onChange={(e) => setF((x) => ({ ...x, unite: e.target.value }))}>
              <option value="DOCUMENT">Document (ex. reliure)</option>
              <option value="FEUILLE">Feuille (ex. plastification)</option>
            </select>
          </Champ>
        )}
        <Champ label="Libellé" hint={impression ? `Laisser vide pour « ${libelleAuto} »` : undefined}>
          <input className="input" value={f.libelle} onChange={(e) => setF((x) => ({ ...x, libelle: e.target.value }))} maxLength={120} />
        </Champ>
        <Champ label={impression ? 'Prix par page (FCFA HT)' : 'Prix (FCFA HT)'}>
          <input className="input num" inputMode="numeric" value={f.prixUnitaire} onChange={(e) => setF((x) => ({ ...x, prixUnitaire: e.target.value.replace(/\D/g, '') }))} autoFocus />
        </Champ>
      </Fenetre>
      <Confirmation ouverte={suppression} titre="Retirer ce tarif ?" message="Il ne sera plus proposé au comptoir. Les ventes passées ne changent pas." libelleOk="Retirer" danger onOk={supprimer} onAnnuler={() => setSuppression(false)} />
    </>
  )
}

// =============================================================== utilisateurs

function SectionUtilisateurs() {
  const { utilisateur: moi } = useSession()
  const { data: utilisateurs } = useUtilisateurs()
  const [edition, setEdition] = useState<Utilisateur | 'nouveau' | null>(null)
  const [reinit, setReinit] = useState<Utilisateur | null>(null)

  return (
    <Section
      id="utilisateurs"
      titre="Utilisateurs"
      description="Le vendeur vend et encaisse. Seul le gérant modifie les prix, les taux, le stock et ces paramètres, et émet les avoirs."
      action={<button type="button" className="btn sm" onClick={() => setEdition('nouveau')}><Icone nom="plus" />Ajouter un utilisateur</button>}
    >
      <div className="table-wrap">
        <table className="table" style={{ minWidth: 640 }}>
          <thead><tr><th style={{ paddingLeft: 20 }}>Nom</th><th>Identifiant</th><th>Rôle</th><th>Dernière connexion</th><th>Statut</th><th style={{ width: 96 }}><span className="sr-only">Actions</span></th></tr></thead>
          <tbody>
            {utilisateurs?.map((u) => (
              <tr key={u.id}>
                <td style={{ paddingLeft: 20, fontWeight: 500 }}>{u.nom}{u.id === moi?.id && <span className="muted"> (vous)</span>}</td>
                <td className="num">{u.login}</td>
                <td>{u.role === 'GERANT' ? 'Gérant' : 'Vendeur'}</td>
                <td className="num muted">{dates.heure(u.derniereConnexion)}</td>
                <td>{u.actif ? <span className="pill ok">Actif</span> : <span className="pill neutral">Désactivé</span>}</td>
                <td style={{ whiteSpace: 'nowrap', paddingRight: 12 }}>
                  <button type="button" className="icon-btn" title="Réinitialiser le mot de passe" aria-label={`Réinitialiser le mot de passe de ${u.nom}`} onClick={() => setReinit(u)}><Icone nom="cle" /></button>
                  <button type="button" className="icon-btn" aria-label={`Modifier ${u.nom}`} onClick={() => setEdition(u)}><Icone nom="crayon" /></button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <FenetreUtilisateur utilisateur={edition} onFermer={() => setEdition(null)} />
      <FenetreReinitialisation utilisateur={reinit} onFermer={() => setReinit(null)} />
    </Section>
  )
}

function FenetreUtilisateur({ utilisateur, onFermer }: { utilisateur: Utilisateur | 'nouveau' | null; onFermer: () => void }) {
  const qc = useQueryClient()
  const toast = useToast()
  const existant = utilisateur && utilisateur !== 'nouveau' ? utilisateur : null
  const [f, setF] = useState({ nom: '', login: '', role: 'VENDEUR' as Role, motDePasse: '', actif: true })
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    setErreur(null)
    if (existant) setF({ nom: existant.nom, login: existant.login, role: existant.role, motDePasse: '', actif: existant.actif })
    else if (utilisateur === 'nouveau') setF({ nom: '', login: '', role: 'VENDEUR', motDePasse: '', actif: true })
  }, [utilisateur]) // eslint-disable-line react-hooks/exhaustive-deps

  async function enregistrer() {
    setEnCours(true)
    setErreur(null)
    try {
      if (existant) await api.put(`/utilisateurs/${existant.id}`, { nom: f.nom, role: f.role, actif: f.actif })
      else await api.post('/utilisateurs', { nom: f.nom, login: f.login, role: f.role, motDePasse: f.motDePasse })
      await qc.invalidateQueries({ queryKey: cles.utilisateurs })
      toast.succes(existant ? 'Utilisateur modifié.' : `Compte « ${f.login} » créé. Il choisira son mot de passe à la première connexion.`)
      onFermer()
    } catch (e) {
      setErreur(messageErreur(e))
    } finally {
      setEnCours(false)
    }
  }

  const valide = f.nom.trim() && (existant || (f.login.trim().length >= 3 && f.motDePasse.length >= 8))

  return (
    <Fenetre
      ouverte={utilisateur !== null}
      titre={existant ? `Modifier ${existant.nom}` : 'Nouvel utilisateur'}
      onFermer={onFermer}
      pied={<><button type="button" className="btn" onClick={onFermer}>Annuler</button><Bouton className="btn primary" enCours={enCours} disabled={!valide} onClick={enregistrer}>Enregistrer</Bouton></>}
    >
      {erreur && <div className="alert err" role="alert">{erreur}</div>}
      <Champ label="Nom complet"><input className="input" value={f.nom} onChange={(e) => setF((x) => ({ ...x, nom: e.target.value }))} maxLength={100} autoFocus /></Champ>
      {!existant && (
        <div className="form-grid">
          <Champ label="Identifiant" hint="Lettres, chiffres, point, tiret"><input className="input" value={f.login} autoComplete="off" onChange={(e) => setF((x) => ({ ...x, login: e.target.value.toLowerCase().replace(/[^a-z0-9._-]/g, '') }))} maxLength={50} /></Champ>
          <Champ label="Mot de passe provisoire" hint="8 caractères minimum, à changer à la 1re connexion"><input className="input" type="text" autoComplete="off" value={f.motDePasse} onChange={(e) => setF((x) => ({ ...x, motDePasse: e.target.value }))} maxLength={72} /></Champ>
        </div>
      )}
      <Champ label="Rôle">
        <select className="input" value={f.role} onChange={(e) => setF((x) => ({ ...x, role: e.target.value as Role }))}>
          <option value="VENDEUR">Vendeur</option>
          <option value="GERANT">Gérant</option>
        </select>
      </Champ>
      {existant && (
        <label className="check"><input type="checkbox" checked={f.actif} onChange={(e) => setF((x) => ({ ...x, actif: e.target.checked }))} /><span>Compte actif (peut se connecter)</span></label>
      )}
    </Fenetre>
  )
}

function FenetreReinitialisation({ utilisateur, onFermer }: { utilisateur: Utilisateur | null; onFermer: () => void }) {
  const toast = useToast()
  const [mdp, setMdp] = useState('')
  const [enCours, setEnCours] = useState(false)
  useEffect(() => setMdp(''), [utilisateur])

  async function valider() {
    if (!utilisateur) return
    setEnCours(true)
    try {
      await api.post(`/utilisateurs/${utilisateur.id}/reinitialiser-mot-de-passe`, { nouveauMotDePasse: mdp })
      toast.succes(`Mot de passe de ${utilisateur.nom} réinitialisé. Il devra le changer à la prochaine connexion.`)
      onFermer()
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <Fenetre
      ouverte={!!utilisateur}
      titre={`Réinitialiser le mot de passe${utilisateur ? ` de ${utilisateur.nom}` : ''}`}
      onFermer={onFermer}
      pied={<><button type="button" className="btn" onClick={onFermer}>Annuler</button><Bouton className="btn primary" enCours={enCours} disabled={mdp.length < 8} onClick={valider}>Réinitialiser</Bouton></>}
    >
      <Champ label="Mot de passe provisoire" hint="8 caractères minimum. Communiquez-le à l'utilisateur.">
        <input className="input" type="text" autoComplete="off" value={mdp} onChange={(e) => setMdp(e.target.value)} maxLength={72} autoFocus />
      </Champ>
    </Fenetre>
  )
}

// ================================================================= sauvegarde

function SectionSauvegarde() {
  const qc = useQueryClient()
  const toast = useToast()
  const { data: etat } = useSauvegardes()
  const [enCours, setEnCours] = useState(false)
  const derniere = etat?.derniere ?? null
  const fichierRecent = etat?.fichiers[0]

  async function sauvegarder() {
    setEnCours(true)
    try {
      const r = await api.post<ResultatSauvegarde>('/sauvegardes')
      await qc.invalidateQueries({ queryKey: cles.sauvegardes })
      toast.succes(`Sauvegarde réussie (${octets(r.tailleOctets)}).`)
    } catch (e) {
      toast.erreur(e)
      await qc.invalidateQueries({ queryKey: cles.sauvegardes })
    } finally {
      setEnCours(false)
    }
  }

  return (
    <Section id="sauvegarde" titre="Sauvegarde" description="Copie complète de la base de données. Copiez régulièrement le dossier de sauvegarde sur une clé USB, hors de la boutique.">
      <div className="card-body" style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
        {derniere && !derniere.succes ? (
          <div className="alert err"><strong>Dernière sauvegarde en échec</strong> · {dates.heure(derniere.date)}<br />{derniere.message}</div>
        ) : fichierRecent ? (
          <div className="alert ok" style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <Icone nom="valide" />
            <span><strong>Dernière sauvegarde</strong> · {dates.heure(fichierRecent.date)} · {octets(fichierRecent.tailleOctets)}</span>
          </div>
        ) : (
          <div className="alert warn">Aucune sauvegarde trouvée. Lancez-en une maintenant pour vérifier que tout fonctionne.</div>
        )}
        <dl className="totals" style={{ maxWidth: 560 }}>
          <dt>Sauvegarde automatique</dt><dd>{etat ? (!etat.automatiqueActive ? 'Désactivée' : etat.planification === '-' ? "À chaque fermeture de l'application" : 'Activée, chaque jour à 20h') : '—'}</dd>
          <dt>Dossier</dt><dd className="num" style={{ wordBreak: 'break-all' }}>{etat?.dossier ?? '—'}</dd>
          <dt>Conservation</dt><dd>{etat ? `${etat.conservationJours} jours` : '—'}</dd>
          <dt>Fichiers présents</dt><dd>{etat?.fichiers.length ?? '—'}</dd>
        </dl>
        <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: 12, paddingTop: 16, borderTop: '1px solid var(--border-soft)' }}>
          <span className="hint" style={{ fontSize: 13 }}>Pour restaurer : menu Démarrer &gt; NOUTTA Facturier &gt; Restaurer une sauvegarde (sur le serveur : restaurer-sauvegarde.bat).</span>
          <Bouton className="btn primary" enCours={enCours} onClick={sauvegarder}>Sauvegarder maintenant</Bouton>
        </div>
      </div>
    </Section>
  )
}
