export const visitPages = {
  HOME: 'Accueil',
  DASHBOARD: 'Vue d’ensemble',
  PRODUCTS: 'Produits',
  FACTURES: 'Factures',
  CLIENTS: 'Clients',
  ANALYSES: 'Analyses en direct',
};

export interface PageCount {
  page: keyof typeof visitPages;
  web: number;
  demo: number;
}
