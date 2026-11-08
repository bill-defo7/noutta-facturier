import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import { useClients } from '../lib/queries'
import { useDiffere } from '../lib/hooks'
import type { Client } from '../lib/types'
import { useSession } from '../auth/session'
import { Confirmation, EnTetePage, LignesChargement, Pagination, Recherche, Vide } from '../components/ui'
import { ClientFormulaire } from '../components/ClientFormulaire'
import { Icone } from '../components/Icone'
import { useToast } from '../components/toasts'

export function ClientsPage() {
  const { estGerant } = useSession()
  const toast = useToast()
  const qc = useQueryClient()
  const [texte, setTexte] = useState('')
  const [page, setPage] = useState(0)
  const q = useDiffere(texte)
  const { data, isLoading } = useClients({ q, page, taille: 15, actif: true })
  const [edition, setEdition] = useState<Client | null | 'nouveau'>(null)
  const [aDesactiver, setADesactiver] = useState<Client | null>(null)
  const [enCours, setEnCours] = useState(false)

  useEffect(() => setPage(0), [q])

  async function desactiver() {
    if (!aDesactiver) return
    setEnCours(true)
    try {
      await api.delete(`/clients/${aDesactiver.id}`)
      await qc.invalidateQueries({ queryKey: ['clients'] })
      toast.succes(`Client « ${aDesactiver.nom} » archivé.`)
      setADesactiver(null)
    } catch (e) {
      toast.erreur(e)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <>
      <EnTetePage
        titre="Clients"
        sousTitre="Entreprises, administrations et clients réguliers"
        actions={<button type="button" className="btn primary" onClick={() => setEdition('nouveau')}><Icone nom="plus" />Nouveau client</button>}
      />
      <div className="page-body">
        <section className="card" style={{ overflow: 'hidden' }} aria-label="Liste des clients">
          <div className="toolbar">
            <Recherche label="Rechercher un client" placeholder="Nom, NIU ou téléphone" valeur={texte} onChange={setTexte} />
          </div>
          <div className="table-wrap">
            <table className="table" style={{ minWidth: 760 }}>
              <thead>
                <tr><th>Nom</th><th>NIU</th><th>Téléphone</th><th>Acompte IR</th><th style={{ width: 160 }}><span className="sr-only">Actions</span></th></tr>
              </thead>
              <tbody>
                {isLoading && <LignesChargement colonnes={5} />}
                {data?.contenu.map((c) => (
                  <tr key={c.id}>
                    <td><div style={{ fontWeight: 500 }}>{c.nom}</div>{c.adresse && <div className="cell-sub">{c.adresse}</div>}</td>
                    <td className="num">{c.niu ?? '—'}</td>
                    <td className="num">{c.telephone ?? '—'}</td>
                    <td>{c.retientAcompteIr ? <span className="pill info">Retenu</span> : <span className="muted">Non</span>}</td>
                    <td style={{ whiteSpace: 'nowrap', textAlign: 'right', paddingRight: 12 }}>
                      <Link className="btn sm" to={`/documents?q=${encodeURIComponent(c.nom)}&periode=tout`}>Documents</Link>
                      <button type="button" className="icon-btn" aria-label={`Modifier ${c.nom}`} onClick={() => setEdition(c)}><Icone nom="crayon" /></button>
                      {estGerant && (
                        <button type="button" className="icon-btn" aria-label={`Archiver ${c.nom}`} onClick={() => setADesactiver(c)}><Icone nom="corbeille" /></button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            {data && data.contenu.length === 0 && (
              <Vide icone="clients" titre={q ? 'Aucun client trouvé' : 'Aucun client enregistré'}>
                Les clients de passage n'ont pas besoin de fiche.
              </Vide>
            )}
          </div>
          {data && <Pagination page={page} totalPages={data.totalPages} total={data.totalElements} unite="client" onPage={setPage} />}
        </section>
      </div>

      <ClientFormulaire ouverte={edition !== null} client={edition === 'nouveau' ? null : edition} onFermer={() => setEdition(null)} />
      <Confirmation
        ouverte={!!aDesactiver}
        titre="Archiver ce client ?"
        message={<>« {aDesactiver?.nom} » ne sera plus proposé à la vente. Ses factures restent consultables.</>}
        libelleOk="Archiver"
        danger
        enCours={enCours}
        onOk={desactiver}
        onAnnuler={() => setADesactiver(null)}
      />
    </>
  )
}
