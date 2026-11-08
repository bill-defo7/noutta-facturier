// Types des réponses de l'API (miroir des DTO Java du backend).

export type Role = 'GERANT' | 'VENDEUR'
export type TypeDocument = 'FACTURE' | 'RECU' | 'PROFORMA' | 'AVOIR'
export type StatutDocument = 'BROUILLON' | 'VALIDE'
export type StatutPaiement = 'NON_PAYE' | 'PARTIEL' | 'PAYE' | 'SANS_OBJET'
export type ModePaiement = 'ESPECES' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'CHEQUE' | 'VIREMENT'
export type EtatStock = 'DISPONIBLE' | 'STOCK_BAS' | 'RUPTURE'
export type Couleur = 'NB' | 'COULEUR'
export type Format = 'A5' | 'A4' | 'A3'
export type Unite = 'PAGE' | 'FEUILLE' | 'DOCUMENT'

export interface Page<T> {
  contenu: T[]
  page: number
  taille: number
  totalElements: number
  totalPages: number
}

export interface Utilisateur {
  id: number
  nom: string
  login: string
  role: Role
  actif: boolean
  doitChangerMotDePasse: boolean
  derniereConnexion: string | null
}

export interface Connexion {
  jeton: string
  expireLe: string
  utilisateur: Utilisateur
}

export interface Parametres {
  raisonSociale: string
  activites: string | null
  rc: string | null
  niu: string | null
  boitePostale: string | null
  ville: string
  email: string | null
  telephone1: string | null
  telephone2: string | null
  logoPresent: boolean
  tvaActive: boolean
  tauxTva: number
  tauxAcompteIr: number
  prefixeFacture: string
  prefixeRecu: string
  prefixeProforma: string
  prefixeAvoir: string
  montantLettresBase: 'TTC' | 'NET'
  objetParDefaut: string | null
  mentionBasPage: string | null
  version: number
}

export interface ApercuNumerotation {
  facture: string
  recu: string
  proforma: string
  avoir: string
}

export interface Categorie {
  id: number
  libelle: string
}

export interface Article {
  id: number
  reference: string
  designation: string
  categorieId: number | null
  categorie: string | null
  prixHt: number
  quantiteStock: number
  seuilAlerte: number
  valeurStockHt: number
  etat: EtatStock
  actif: boolean
  version: number
}

export interface StatistiquesStock {
  articlesActifs: number
  stockBas: number
  ruptures: number
  valeurStockHt: number
}

export interface RapportImport {
  crees: number
  misAJour: number
  erreurs: { ligne: number; message: string }[]
}

export interface Mouvement {
  id: number
  articleId: number
  reference: string
  designation: string
  type: 'ENTREE' | 'SORTIE' | 'AJUSTEMENT' | 'RETOUR'
  quantite: number
  stockApres: number
  motif: string | null
  fournisseur: string | null
  documentId: number | null
  date: string
}

export interface Tarif {
  id: number
  categorie: 'IMPRESSION' | 'FINITION'
  libelle: string
  couleur: Couleur | null
  format: Format | null
  rectoVerso: boolean | null
  prixUnitaire: number
  unite: Unite
  ordre: number
}

export interface LigneCalculee {
  tarifImpressionId: number
  designation: string
  quantite: number
  prixUnitaireHt: number
  montantHt: number
}

export interface Client {
  id: number
  nom: string
  adresse: string | null
  niu: string | null
  telephone: string | null
  email: string | null
  retientAcompteIr: boolean
  actif: boolean
}

export interface DocumentResume {
  id: number
  type: TypeDocument
  numero: string | null
  statut: StatutDocument
  date: string | null
  clientNom: string | null
  totalTtc: number
  netAPayer: number
  resteAPayer: number
  statutPaiement: StatutPaiement
  creePar: string
  creeLe: string
}

export interface LigneDocument {
  id: number
  ordre: number
  articleId: number | null
  tarifImpressionId: number | null
  ligneOrigineId: number | null
  reference: string | null
  designation: string
  quantite: number
  prixUnitaireHt: number
  montantHt: number
}

export interface PaiementDoc {
  id: number
  date: string
  mode: ModePaiement
  montant: number
  montantRecu: number | null
  monnaieRendue: number
  reference: string | null
  banque: string | null
  numeroCompte: string | null
}

export interface DocumentDetail {
  id: number
  type: TypeDocument
  numero: string | null
  statut: StatutDocument
  date: string | null
  clientId: number | null
  clientNom: string | null
  clientAdresse: string | null
  clientNiu: string | null
  objet: string | null
  tauxTva: number
  tauxAcompteIr: number
  appliqueAcompteIr: boolean
  totalHt: number
  montantTva: number
  totalTtc: number
  montantAcompteIr: number
  netAPayer: number
  montantPaye: number
  montantAvoirs: number
  resteAPayer: number
  statutPaiement: StatutPaiement
  montantEnLettres: string
  documentOrigineId: number | null
  documentOrigineNumero: string | null
  motif: string | null
  creePar: string
  creeLe: string
  validePar: string | null
  valideLe: string | null
  version: number
  lignes: LigneDocument[]
  paiements: PaiementDoc[]
  avoirs: DocumentResume[]
}

export interface DemandeLigne {
  articleId?: number
  tarifImpressionId?: number
  reference?: string
  designation?: string
  quantite: number
  prixUnitaireHt?: number
}

export interface DemandeDocument {
  type: TypeDocument
  clientId?: number | null
  clientNom?: string | null
  clientAdresse?: string | null
  clientNiu?: string | null
  objet?: string | null
  appliquerAcompteIr?: boolean | null
  lignes: DemandeLigne[]
}

export interface DemandePaiement {
  mode: ModePaiement
  montant: number
  montantRecu?: number | null
  reference?: string | null
  banque?: string | null
  numeroCompte?: string | null
}

export interface Synthese {
  du: string
  au: string
  chiffreAffairesTtc: number
  chiffreAffairesHt: number
  nombreVentes: number
  panierMoyen: number
  montantAvoirs: number
  impayesMontant: number
  impayesNombre: number
}

export interface PointJour { jour: string; chiffreAffairesTtc: number; nombreVentes: number }
export interface ArticleVendu { reference: string | null; designation: string; nature: string; quantite: number; montantHt: number }
export interface ParMode { mode: ModePaiement; montant: number; nombre: number }
export interface ParVendeur { utilisateurId: number; nom: string; nombreVentes: number; chiffreAffairesTtc: number }
export interface ParActivite { activite: 'FOURNITURES' | 'IMPRESSION' | 'AUTRES'; montantHt: number }

export interface ResultatSauvegarde { succes: boolean; date: string; fichier: string | null; tailleOctets: number; message: string }
export interface EtatSauvegarde {
  automatiqueActive: boolean
  planification: string
  dossier: string
  conservationJours: number
  derniere: ResultatSauvegarde | null
  fichiers: { nom: string; date: string; tailleOctets: number }[]
}
