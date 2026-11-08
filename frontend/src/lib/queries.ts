// Accès aux données serveur avec TanStack Query : cache partagé entre les écrans,
// rechargement automatique après chaque modification (invalidation par clé).

import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from './api'
import type {
  ApercuNumerotation, Article, ArticleVendu, Categorie, Client, DocumentDetail, DocumentResume,
  EtatSauvegarde, Mouvement, Page, ParActivite, ParMode, ParVendeur, Parametres, PointJour,
  StatistiquesStock, Synthese, Tarif, Utilisateur,
} from './types'

export const cles = {
  parametres: ['parametres'] as const,
  numerotation: ['numerotation'] as const,
  categories: ['categories'] as const,
  articles: (f: object) => ['articles', f] as const,
  tousArticles: ['articles', 'tous'] as const,
  statsStock: ['articles', 'statistiques'] as const,
  mouvements: (f: object) => ['mouvements', f] as const,
  tarifs: ['tarifs'] as const,
  clients: (f: object) => ['clients', f] as const,
  documents: (f: object) => ['documents', f] as const,
  document: (id: number) => ['document', id] as const,
  rapports: (nom: string, du: string, au: string) => ['rapports', nom, du, au] as const,
  utilisateurs: ['utilisateurs'] as const,
  sauvegardes: ['sauvegardes'] as const,
}

/** Clés à recharger après une vente ou une opération sur un document. */
export const apresVente = [['documents'], ['document'], ['articles'], ['mouvements'], ['rapports'], ['numerotation']]

export const useParametres = () =>
  useQuery({ queryKey: cles.parametres, queryFn: () => api.get<Parametres>('/parametres'), staleTime: 5 * 60_000 })

export const useNumerotation = () =>
  useQuery({ queryKey: cles.numerotation, queryFn: () => api.get<ApercuNumerotation>('/parametres/numerotation') })

export const useCategories = () =>
  useQuery({ queryKey: cles.categories, queryFn: () => api.get<Categorie[]>('/categories'), staleTime: 5 * 60_000 })

export interface FiltreArticles {
  q?: string
  categorieId?: number
  etat?: string
  page?: number
  taille?: number
  tri?: string
}

export const useArticles = (f: FiltreArticles) =>
  useQuery({
    queryKey: cles.articles(f),
    queryFn: () => api.get<Page<Article>>('/articles', { ...f }),
    placeholderData: keepPreviousData,
  })

export const useTousArticles = () =>
  useQuery({
    queryKey: cles.tousArticles,
    queryFn: async () => (await api.get<Page<Article>>('/articles', { taille: 500 })).contenu,
  })

export const useStatistiquesStock = () =>
  useQuery({ queryKey: cles.statsStock, queryFn: () => api.get<StatistiquesStock>('/articles/statistiques') })

export const useMouvements = (f: { articleId?: number; taille?: number }) =>
  useQuery({ queryKey: cles.mouvements(f), queryFn: () => api.get<Page<Mouvement>>('/stock/mouvements', { ...f }) })

export const useTarifs = () =>
  useQuery({ queryKey: cles.tarifs, queryFn: () => api.get<Tarif[]>('/impression/tarifs'), staleTime: 5 * 60_000 })

export const useClients = (f: { q?: string; page?: number; taille?: number; actif?: boolean }) =>
  useQuery({
    queryKey: cles.clients(f),
    queryFn: () => api.get<Page<Client>>('/clients', { ...f }),
    placeholderData: keepPreviousData,
  })

export interface FiltreDocuments {
  type?: string
  statut?: string
  paiement?: string
  q?: string
  du?: string
  au?: string
  page?: number
  taille?: number
}

export const useDocuments = (f: FiltreDocuments) =>
  useQuery({
    queryKey: cles.documents(f),
    queryFn: () => api.get<Page<DocumentResume>>('/documents', { ...f }),
    placeholderData: keepPreviousData,
  })

export const useDocument = (id: number) =>
  useQuery({ queryKey: cles.document(id), queryFn: () => api.get<DocumentDetail>(`/documents/${id}`) })

export const useSynthese = (du: string, au: string) =>
  useQuery({ queryKey: cles.rapports('synthese', du, au), queryFn: () => api.get<Synthese>('/rapports/synthese', { du, au }) })

export const useParJour = (du: string, au: string) =>
  useQuery({ queryKey: cles.rapports('par-jour', du, au), queryFn: () => api.get<PointJour[]>('/rapports/par-jour', { du, au }) })

export const useMeilleursArticles = (du: string, au: string) =>
  useQuery({
    queryKey: cles.rapports('meilleurs-articles', du, au),
    queryFn: () => api.get<ArticleVendu[]>('/rapports/meilleurs-articles', { du, au, limite: 8 }),
  })

export const useParMode = (du: string, au: string) =>
  useQuery({ queryKey: cles.rapports('par-mode', du, au), queryFn: () => api.get<ParMode[]>('/rapports/par-mode-paiement', { du, au }) })

export const useParVendeur = (du: string, au: string) =>
  useQuery({ queryKey: cles.rapports('par-vendeur', du, au), queryFn: () => api.get<ParVendeur[]>('/rapports/par-vendeur', { du, au }) })

export const useParActivite = (du: string, au: string) =>
  useQuery({ queryKey: cles.rapports('par-activite', du, au), queryFn: () => api.get<ParActivite[]>('/rapports/par-activite', { du, au }) })

export const useUtilisateurs = (actif = true) =>
  useQuery({ queryKey: cles.utilisateurs, queryFn: () => api.get<Utilisateur[]>('/utilisateurs'), enabled: actif })

export const useSauvegardes = (actif = true) =>
  useQuery({ queryKey: cles.sauvegardes, queryFn: () => api.get<EtatSauvegarde>('/sauvegardes'), enabled: actif })
