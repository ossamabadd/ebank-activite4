# Activité pratique Angular : gestion de produits

L'exercice et les trois approfondissements sont intégrés au client `frontend` et au backend `inventory-service` existants. Le client conserve Angular **21** (compatible avec les concepts Angular **19+** demandés), l'architecture standalone et les prix **MAD** de la facturation. Le nom existant `facture-client` est conservé plutôt que de créer un second projet `inset-app`. Aucun NgModule ni installation globale d'Angular CLI n'est nécessaire.

## Démarrage de l'exercice

Prérequis : Java 17+, Node.js 24 et npm.

Depuis la racine du dépôt :

```powershell
.\scripts\Start-Angular.ps1
```

Ce script vérifie le backend, installe les dépendances du client, compile Angular, puis lance les deux processus en arrière-plan. Avec les dépendances et les builds déjà prêts :

```powershell
.\scripts\Start-Angular.ps1 -SkipBuild
```

Ouvrir [l'accueil](http://localhost:4200/home) ou [les produits](http://localhost:4200/products). Le backend est [http://localhost:8083/products](http://localhost:8083/products). Ce profil ne nécessite ni Eureka, ni Config Server, ni Gateway. Le port 8083 doit être libre : le chatbot existant utilise aussi ce port dans le mode EBank.

Pour arrêter les processus démarrés par le script :

```powershell
.\scripts\Stop-Angular.ps1
```

Les journaux sont dans `.runtime/angular-*.log`. Les données H2, y compris les sélections, restent en base pendant l'exécution et sont réinitialisées au redémarrage par défaut. Pour les conserver entre redémarrages, définir `INVENTORY_DB_URL=jdbc:h2:file:./.data/angular-products` avant le lancement.

Lancement manuel, dans deux terminaux après compilation :

```powershell
java -jar inventory-service/target/inventory-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=angular --server.port=8083
```

```powershell
cd frontend
npm ci
npm run start:angular
```

## Correspondance avec le sujet

| Attendu | Réalisation |
| --- | --- |
| Standalone | `bootstrapApplication`, `app.config.ts`, composants standalone, injection avec `inject` |
| Bootstrap 5 et Bootstrap Icons | Dépendances npm locales, imports dans `styles.css`, badges et icônes du catalogue |
| Navigation | `/home`, `/products`, `RouterLink`, `RouterLinkActive`, `RouterOutlet`, redirection initiale vers `/home` |
| Contrôle de flux | `@if`, `@else`, `@for (...; track product.id)` dans `products.component.html` |
| Service Angular | `services/product.service.ts`, modèle `Product` typé et injection dans le composant |
| HTTP et RxJS | `provideHttpClient`, GET/POST/PUT/PATCH/DELETE retournent des Observables ; `subscribe`, `finalize`, `takeUntilDestroyed` |
| CORS | Appels directs :4200 → :8083 ; origines locales autorisées avec `@CrossOrigin` ; prise en charge des preflights |
| Liste | ID, nom, référence, prix avec `CurrencyPipe`, stock, statut et actions |
| Suppression | Confirmation native, DELETE HTTP, rechargement, messages d'erreur et de succès |
| Formulaire d'ajout | Formulaire `ngModel`, validation nom/référence/prix/stock, case de sélection ; modification également disponible |
| Toggle Selection | Badge cliquable accessible au clavier, PATCH `{ selected: boolean }`, valeur persistée en JPA |
| Filtre dynamique | Recherche immédiate par nom/référence, filtres de sélection combinables, pagination de dix lignes |

Le service charge toutes les pages du backend avant de filtrer : les résultats ne sont pas limités aux 20 ou 100 premiers produits. Les chargements, erreurs, catalogue vide et recherches sans résultat ont des vues distinctes. Les actions en cours désactivent les commandes concernées.

## Contrat HTTP

Le profil de l'exercice expose `/products`. L'alias `/api/products` reste disponible pour le Gateway et la facturation.

| Méthode | Route | Corps / résultat |
| --- | --- | --- |
| GET | `/products?page=0&size=100&search=` | Tableau paginé ; `size` entre 1 et 100 |
| GET | `/products/{id}` | Un produit, ou 404 |
| POST | `/products` | `{ sku, name, unitPrice, quantity, selected }` ; 201 |
| PUT | `/products/{id}` | Modification ; `selected` facultatif pour préserver les clients existants |
| PATCH | `/products/{id}/selection` | `{ "selected": true }` ou `false` ; ne change ni le prix ni le stock |
| DELETE | `/products/{id}` | 204 |

`selected` vaut `false` par défaut à la création. Le PATCH refuse une valeur absente ou `null`. Une référence déjà utilisée renvoie 409. Les appels CORS sont autorisés depuis `http://localhost:4200` et `http://127.0.0.1:4200`.

## Mode facturation existant

`scripts/Start-Billing.ps1` et `npm start` conservent le proxy `/api` vers le Gateway :8080 et Inventory :8084. Le profil Angular et le mode facturation sont deux lancements alternatifs du même client. `/produits` redirige vers `/products`, et l'ancien tableau de bord se trouve à `/dashboard`.

## Vérification

```powershell
.\mvnw.cmd -B -ntp -pl inventory-service,billing-service -am verify
cd frontend
npm run build
npm run build:angular
```

Les tests Inventory couvrent le CRUD, la validation, les références uniques, la persistance des sélections, la conservation du prix/stock et du statut lors d'une mise à jour ancienne, les entrées PATCH invalides et CORS (preflight et requête réelle). Les tests Billing vérifient la compatibilité avec les factures existantes.

Vérification effectuée le 9 novembre 2026 : **13 tests backend réussis** (6 Inventory, 7 Billing), compilation production réussie dans les deux configurations, scripts de démarrage/arrêt testés. Le parcours Playwright a validé création, modification, sélection après rechargement, CORS réel, recherche, filtres combinés, formulaire invalide, référence en doublon, annulation/confirmation de suppression, navigation et affichage mobile à 390 px. Les cas service indisponible, catalogue vide et catalogue de 101 produits ont été simulés dans le navigateur ; la pagination HTTP a bien chargé les pages 0 et 1, y compris le produit 101. Le produit temporaire de test a été supprimé. Une dernière ouverture sans simulation retrouve les cinq produits initiaux, les icônes chargées et aucune erreur d'exécution. Captures disponibles dans `output/playwright/angular-*.png`.

Ressources : [HttpClient et Observables](https://angular.dev/guide/http/making-requests), [nettoyage des souscriptions](https://angular.dev/ecosystem/rxjs-interop/take-until-destroyed), [CORS Spring MVC](https://docs.spring.io/spring-framework/reference/web/webmvc-cors.html), [Bootstrap 5](https://getbootstrap.com/docs/5.3/).
