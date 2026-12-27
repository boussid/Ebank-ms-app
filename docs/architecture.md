# Architecture E-Bank

GitHub affiche directement les schémas Mermaid ci-dessous. Dans IntelliJ, il faut le plugin Mermaid ; sinon, collez le code dans https://mermaid.live.

## Vue d'ensemble

```mermaid
flowchart LR
  subgraph Utilisateurs
    CLI[Client<br/>Angular]
    CON[Conseiller<br/>Angular]
    TG[Client<br/>Telegram]
  end

  KC[(Keycloak<br/>realm ebank)]
  GW[API Gateway<br/>:8888]
  DS[Discovery<br/>Eureka :8761]
  CS[Config Service<br/>:9999]

  subgraph Microservices[Microservices métier]
    CUS[customer-service<br/>:8056]
    EB[ebank-service<br/>:8057]
    CR[credit-service<br/>:8059]
    ST[statement-service<br/>Spring Batch :8060]
    AN[analytics-service<br/>Kafka Streams :8061]
  end

  BOT[ebank-bot<br/>Chatbot IA + client MCP :8058]
  LLM[Ollama<br/>qwen2.5:7b]
  K[[Kafka<br/>topic bank-operations]]
  DBC[(BD Crédit)]
  DBR[(BD Relevés)]
  DBE[(BD Comptes<br/>+ opérations)]
  CRON{{Planification<br/>1er du mois 3 h}}

  CLI -- connexion --> KC
  CON -- connexion --> KC
  CLI -- JWT --> GW
  CON -- JWT --> GW
  GW --> CUS & EB & CR & ST & AN
  GW -. découverte .-> DS

  TG -- Bot API --> BOT
  BOT <--> LLM
  BOT -- jeton BOT<br/>client credentials --> KC
  BOT == MCP ==> CR
  BOT == MCP ==> CUS
  BOT == MCP ==> EB

  CR --- DBC
  EB --- DBE
  EB -- événement après<br/>chaque opération --> K
  K --> AN
  AN -. SSE mise à jour .-> GW

  CRON --> ST
  ST -- jeton BATCH --> KC
  ST -- lecture des opérations<br/>GET /statement-data --> EB
  ST --- DBR

  CS -. configuration commune .-> Microservices
```

Tous les services s'enregistrent dans Eureka et lisent leur configuration commune (Eureka, Keycloak, Kafka) dans le Config Service.

## Rôle de Keycloak

| Rôle | Qui | Ce qu'il permet |
|---|---|---|
| `CLIENT` | adam, hiba | Déposer et suivre ses crédits, consulter et télécharger ses relevés. Le jeton porte `customer_id` : un client ne voit que ses données. |
| `CONSEILLER` | conseiller | Décider des crédits, saisir des opérations, suivre l'activité en direct, lancer les relevés. |
| `BOT` | compte de service `ebank-bot` | Appeler les outils MCP (crédit, clients, comptes) pour le compte d'un client Telegram lié. |
| `BATCH` | compte de service `statement-service` | Lire les opérations d'un mois dans ebank-service. |

Chaque microservice vérifie lui-même le jeton (resource server OAuth2) : passer à côté de la gateway ne donne aucun droit.

## Dépôt d'une demande de crédit : les deux chemins

```mermaid
sequenceDiagram
  autonumber
  actor C as Client
  participant A as Angular
  participant KC as Keycloak
  participant GW as Gateway
  participant CR as credit-service
  C->>A: Formulaire « Demander un crédit »
  A->>KC: Connexion (PKCE)
  KC-->>A: JWT (rôle CLIENT, customer_id)
  A->>GW: POST /CREDIT-SERVICE/credits + JWT
  GW->>CR: Transmet la requête
  CR->>CR: Vérifie le JWT, prend customer_id du jeton
  CR-->>A: Demande EN_ATTENTE (canal ANGULAR)
```

```mermaid
sequenceDiagram
  autonumber
  actor C as Client
  participant T as Telegram
  participant B as ebank-bot
  participant L as Ollama (LLM)
  participant KC as Keycloak
  participant CR as credit-service (MCP)
  C->>T: /lier AB23CD45 (code créé sur le site, menu Telegram)
  T->>B: Commande /lier
  B->>CR: Outil MCP de liaison (chat Telegram ↔ client)
  C->>T: « Je voudrais un crédit de 50 000 DH sur 24 mois »
  T->>B: Message
  B->>B: Reconnaît une demande de crédit, extrait montant et durée
  B-->>C: Récapitulatif + boutons Confirmer / Annuler
  C->>B: Confirmer
  B->>KC: client_credentials (rôle BOT)
  B->>CR: Outil MCP de dépôt + jeton BOT + identifiant du chat
  CR->>CR: Retrouve le client lié au chat, crée la demande
  CR-->>B: Référence CR-2026-… (canal TELEGRAM)
  B-->>C: Référence, suivi avec /demandes
  Note over B,L: Les autres questions (« quel est mon solde ? ») partent vers le LLM,<br/>qui appelle les outils MCP de customer-service et ebank-service.
```

Les deux chemins finissent dans la même table : le conseiller voit et traite les demandes de la même façon.

## Opérations, Kafka et tableau de bord en direct

```mermaid
sequenceDiagram
  participant CON as Conseiller (Angular)
  participant EB as ebank-service
  participant K as Kafka
  participant AN as analytics-service
  CON->>EB: POST /accounts/{id}/operations
  EB->>EB: Enregistre l'opération et le nouveau solde (transaction)
  EB->>K: Après commit : événement (clé = compte)
  K->>AN: Kafka Streams agrège par compte et par jour
  AN-->>CON: SSE « update »
  CON->>AN: GET /stats?from&to
```

## Relevés mensuels (Spring Batch)

`monthlyStatementJob` avec le paramètre `month` :

1. **ItemReader** : lit dans ebank-service les comptes ayant au moins une opération dans le mois, avec leurs opérations et le solde d'ouverture.
2. **ItemProcessor** : calcule les totaux des débits et des crédits et le solde de clôture, et refuse un relevé incohérent.
3. **ItemWriter** : écrit un relevé unique par (compte, mois). Une relance met à jour le relevé au lieu d'en créer un second.
