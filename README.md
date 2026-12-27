# E-Bank – application microservices

Projet Spring Boot / Spring Cloud avec un front Angular, Keycloak, Kafka, Spring Batch et un chatbot Telegram qui dépose des demandes de crédit par MCP.

![Architecture](docs/architecture.svg)

Le détail (rôles Keycloak, les deux chemins de dépôt de crédit, l'appel MCP, Kafka, le batch) est dans [docs/architecture.md](docs/architecture.md).

## Services

| Service | Port | Rôle |
|---|---|---|
| discovery-service | 8761 | Annuaire Eureka |
| config-service | 9999 | Configuration commune (Eureka, Keycloak, Kafka) |
| gateway-service | 8888 | Point d'entrée unique d'Angular, contrôle des rôles |
| customer-service | 8056 | Clients (outils MCP de consultation) |
| ebank-service | 8057 | Comptes et opérations, publie chaque opération dans Kafka |
| ebank-bot | 8058 | Bot Telegram, chatbot IA (Ollama) et client MCP |
| credit-service | 8059 | Demandes de crédit (REST + serveur MCP) |
| statement-service | 8060 | Relevés mensuels avec Spring Batch |
| analytics-service | 8061 | Statistiques en direct avec Kafka Streams |
| Keycloak | 8180 | Authentification (Docker) |
| Kafka | 9092 | Bus d'événements (Docker) |
| ebank-angular | 4200 | Interface client et conseiller |

## Prérequis

- JDK 21 ou plus récent, Maven (ou le wrapper `mvnw`)
- Docker Desktop (Keycloak et Kafka)
- Node.js 20+ et npm (Angular)
- [Ollama](https://ollama.com) avec le modèle : `ollama pull qwen2.5:7b`
- Pour Telegram : un bot créé avec @BotFather

## Configuration des secrets

Les secrets ne sont jamais dans Git. Copiez `ebank-bot/src/main/resources/secrets.properties.example` vers `secrets.properties` dans le même dossier (ce fichier est ignoré par Git), puis renseignez `telegram.token`.

Les mots de passe et secrets du fichier `keycloak/ebank-realm.json` servent uniquement à la démonstration en local.

## Lancement

1. Démarrer Docker Desktop et Ollama.
2. Lancer Keycloak et Kafka depuis la racine du projet :
   ```
   docker compose up -d
   ```
   Après une modification de `keycloak/ebank-realm.json`, relancer avec `docker compose up -d --force-recreate keycloak` pour réimporter le realm.
3. Lancer les services Spring Boot dans cet ordre (attendre « Started … » à chaque fois) :
   1. discovery-service
   2. config-service
   3. customer-service, ebank-service, credit-service
   4. statement-service, analytics-service
   5. gateway-service
   6. ebank-bot (en dernier : il se connecte aux serveurs MCP au démarrage)
4. Lancer Angular :
   ```
   cd ebank-angular
   npm install
   npm start
   ```
   puis ouvrir http://localhost:4200.

Vérifications rapides : Eureka sur http://localhost:8761 doit lister 7 services (tous sauf discovery et config), et http://localhost:9999/ebank-service/default doit renvoyer la configuration commune.

Les données des comptes, des opérations et des relevés sont gardées dans `~/ebank-data` (H2 fichier). Pour repartir de zéro, arrêtez les services et supprimez ce dossier.

## Comptes de démonstration

| Utilisateur | Mot de passe | Rôle | Client |
|---|---|---|---|
| adam | adam123 | CLIENT | n° 2 |
| hiba | hiba123 | CLIENT | n° 3 |
| conseiller | conseiller123 | CONSEILLER | – |

Console Keycloak : http://localhost:8180, `admin` / `admin`.

Deux comptes de service sont aussi créés : `ebank-bot` (rôle BOT, appels MCP) et `statement-service` (rôle BATCH, lecture des opérations).

## Scénarios de démonstration

### 1. Crédit déposé depuis Angular

1. Se connecter avec **adam**, menu *Demander un crédit*, déposer 50 000 DH sur 24 mois.
2. *Mes demandes* : la demande est **En attente**, canal « Site web ».
3. Se déconnecter, se connecter avec **conseiller**, menu *Crédits* : traiter la demande avec un motif.
4. Revenir avec adam : la demande est **Acceptée** (ou Refusée) avec le motif.

### 2. Crédit déposé depuis Telegram (MCP)

1. Avec **adam**, menu *Telegram* : créer un code, puis envoyer `/lier CODE` au bot.
2. Envoyer au bot : « Je voudrais un crédit de 90 000 DH sur 48 mois », puis appuyer sur **Confirmer**.
3. Le bot répond avec la référence. Le dépôt passe par l'outil MCP de credit-service, avec le jeton du compte de service `ebank-bot`.
4. Le conseiller voit la demande (canal « Telegram ») et la traite. `/demandes` dans Telegram affiche la décision.

### 3. Opérations et tableau de bord en direct (Kafka)

1. Avec **conseiller**, ouvrir *Activité* dans un onglet : le badge **En direct** s'affiche.
2. Dans un second onglet, menu *Opérations* : choisir un compte, enregistrer un crédit puis un débit.
3. Le premier onglet se met à jour seul : nombre d'opérations, totaux des débits et des crédits par compte et par jour. Les filtres de dates limitent la période.
4. Un débit supérieur au solde est refusé (« Solde insuffisant »).
5. Pour une démo plus vivante : bouton **Simuler des opérations** sur la page *Activité*. ebank-service enregistre une opération aléatoire toutes les 2 secondes (mêmes règles, même publication Kafka) et s'arrête seul après 3 minutes, ou avec **Arrêter la simulation**.

### 4. Relevés mensuels (Spring Batch)

1. Avec **conseiller**, menu *Relevés* : choisir le mois écoulé et cliquer sur **Générer les relevés**. Le résultat indique le nombre de relevés créés.
2. Vérifier un relevé : solde initial + crédits − débits = solde final.
3. Cliquer de nouveau sur **Générer les relevés** pour le même mois : 0 créé, tous **mis à jour**. Il n'y a pas de doublon.
4. Se connecter avec **adam**, menu *Mes relevés* : voir le détail des opérations et **Télécharger (CSV)**. Un client ne voit que ses propres relevés.

Le job tourne aussi seul le 1er de chaque mois à 3 h pour le mois précédent.

### 5. Sécurité (PowerShell)

Chaque service vérifie lui-même le jeton : passer à côté de la gateway ne donne aucun droit.
Copiez ces lignes dans PowerShell, services lancés. La fonction `Test-Api` affiche le code HTTP obtenu.

```powershell
# Jeton d'un utilisateur de démonstration (client "ebank-demo", réservé aux tests en local)
function Get-Token($user, $password) {
  (Invoke-RestMethod -Method Post "http://localhost:8180/realms/ebank/protocol/openid-connect/token" `
    -Body @{ grant_type = "password"; client_id = "ebank-demo"; username = $user; password = $password }).access_token
}

# Affiche le code HTTP d'un appel (200, 401, 403, 404...)
function Test-Api($method, $url, $token) {
  $headers = @{}
  if ($token) { $headers.Authorization = "Bearer $token" }
  try {
    $r = Invoke-WebRequest -Method $method -Uri $url -Headers $headers -UseBasicParsing
    "$($r.StatusCode)  $method $url"
  } catch {
    "$([int]$_.Exception.Response.StatusCode)  $method $url"
  }
}

$adam = Get-Token "adam" "adam123"
$conseiller = Get-Token "conseiller" "conseiller123"
```

| Commande | Résultat attendu | Ce que ça prouve |
|---|---|---|
| `Test-Api GET http://localhost:8888/EBANK-SERVICE/accounts` | **401** | Sans jeton, la gateway refuse |
| `Test-Api GET http://localhost:8057/accounts` | **401** | Appeler ebank-service en direct ne contourne pas la sécurité |
| `Test-Api GET http://localhost:8056/customers` | **401** | Pareil pour customer-service |
| `Test-Api GET http://localhost:8888/EBANK-SERVICE/accounts $adam` | **403** | Un client ne voit pas les comptes de la banque |
| `Test-Api GET http://localhost:8888/ANALYTICS-SERVICE/stats $adam` | **403** | Le tableau de bord est réservé au conseiller |
| `Test-Api POST "http://localhost:8888/STATEMENT-SERVICE/statements/generate?month=2026-11" $adam` | **403** | Un client ne lance pas le batch |
| `Test-Api GET http://localhost:8057/statement-data?month=2026-11 $conseiller` | **403** | Seul le compte de service BATCH lit les opérations du mois |
| `Test-Api POST http://localhost:8059/mcp $conseiller` | **403** | Les outils MCP sont réservés au compte de service du bot |
| `Test-Api GET http://localhost:8888/EBANK-SERVICE/accounts $conseiller` | **200** | Le conseiller, lui, a accès |

Un client ne peut pas lire le relevé d'un autre client (le service répond 404, sans dire que le relevé existe) :

```powershell
# Un relevé du client n° 1 (pas adam, qui est le client n° 2)
$autre = (Invoke-RestMethod "http://localhost:8888/STATEMENT-SERVICE/statements?month=2026-11" `
  -Headers @{ Authorization = "Bearer $conseiller" }) | Where-Object { $_.customerId -ne 2 } | Select-Object -First 1
Test-Api GET "http://localhost:8888/STATEMENT-SERVICE/statements/$($autre.id)" $adam          # 404
Test-Api GET "http://localhost:8888/STATEMENT-SERVICE/statements/$($autre.id)" $conseiller    # 200
```

Les jetons durent 5 minutes : relancez les deux lignes `Get-Token` si vous obtenez 401 avec un jeton.

## Tests

Depuis la racine du projet (PowerShell) :

```
.\mvnw -f ebank-service test
.\mvnw -f analytics-service test
.\mvnw -f statement-service test
.\mvnw -f credit-service test
```

Ou dans IntelliJ : clic droit sur le dossier `src/test/java` d'un module, puis *Run 'All Tests'*.

Les tests couvrent l'enregistrement des opérations, la topologie Kafka Streams (TopologyTestDriver), le job Spring Batch (calcul, relance sans doublon, données incohérentes) et les règles d'accès.
