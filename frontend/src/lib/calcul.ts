// Aperçu des totaux à l'écran, avec exactement les mêmes règles que le serveur
// (le serveur reste la référence : il recalcule tout à la validation).

export interface Totaux {
  totalHt: number
  montantTva: number
  totalTtc: number
  montantAcompteIr: number
  netAPayer: number
}

/** base × taux % arrondi au franc (0,5 au-dessus), calcul entier pour éviter les erreurs de virgule. */
export function pourcentage(base: number, tauxPourcent: number): number {
  if (!base || !tauxPourcent) return 0
  const tauxCentiemes = Math.round(tauxPourcent * 100)
  return Math.round((base * tauxCentiemes) / 10_000)
}

export function calculerTotaux(montantsHt: number[], tauxTva: number, tauxIr: number, appliquerIr: boolean): Totaux {
  const totalHt = montantsHt.reduce((s, m) => s + m, 0)
  const montantTva = pourcentage(totalHt, tauxTva)
  const totalTtc = totalHt + montantTva
  const montantAcompteIr = appliquerIr ? pourcentage(totalHt, tauxIr) : 0
  return { totalHt, montantTva, totalTtc, montantAcompteIr, netAPayer: totalTtc - montantAcompteIr }
}
