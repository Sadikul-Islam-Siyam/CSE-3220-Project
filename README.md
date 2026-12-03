# ReturnLoop

ReturnLoop manages QR-tagged reusable food containers across partner locations. Buyers use a simulated wallet, sellers issue and receive containers, and administrators manage the catalog and partner locations. An inspection settles the deposit and determines whether the container goes to cleaning, repair, or retirement.

## Run locally

1. Install Docker Engine/Desktop with Compose v2.
2. Copy .env.example to .env. Set DB_PASSWORD, a randomly generated JWT_SECRET of at least 32 bytes, and the two admin variables for a demo account.
3. Run `docker compose up --build`. Open http://localhost:8080. Health is at http://localhost:8080/actuator/health.

The wallet uses simulated funds. Use the camera on browsers that support QR detection, scan the generated PNG label with a keyboard-style scanner, or enter its UUID manually. The web UI uses same-origin browser JavaScript and needs no separate frontend build.

## Demo workflow

1. Register a buyer. Sign in as the buyer, record the account ID shown in the header, and simulate a top-up of 50.00.
2. Sign in as the configured admin. Create two sellers and a partner location for each seller. Create a container type with a 10.00 deposit, a 2.00 daily late fee and a 5-day limit. Register a container at the first partner and copy its QR ID.
3. Sign in as the first seller and issue the container to the buyer ID. The buyer balance becomes 40.00.
4. Sign in as the second seller, receive the QR at that location, and inspect the returned borrow as PASS. The buyer balance becomes 50.00 for an on-time return, and the container enters CLEANING.
5. Complete cleaning at the receiving location and confirm the container becomes AVAILABLE there. View the borrow history and the buyer ledger.

## Architecture

```mermaid
flowchart TD
    UI["Same-origin web UI"] --> API["Spring Security and REST controllers"]
    API --> ID["Identity and partner directory"]
    API --> PACK["Packaging and borrow service"]
    API --> WALLET["Wallet service"]
    PACK --> ID
    PACK --> WALLET
    ID --> DB["PostgreSQL"]
    PACK --> DB
    WALLET --> DB
    WALLET --> EVENT["After-commit settlement notification"]
```

Borrow and settlement operations use a single database transaction with row locks on the container and buyer wallet. Every ledger transaction stores balanced postings. Late fees use the terms saved at issue time and the physical return timestamp. Penalty policies cap deductions at the deposit.

```mermaid
erDiagram
    ROLES ||--o{ USERS : authorizes
    USERS ||--o{ IDENTITY_SESSIONS : opens
    USERS ||--o| PARTNERS : operates
    USERS ||--o{ BORROWS : requests
    PARTNERS ||--o{ CONTAINERS : holds
    CONTAINER_TYPES ||--o{ CONTAINERS : classifies
    CONTAINERS ||--o{ BORROWS : records
    PARTNERS ||--o{ BORROWS : issues
    PARTNERS o|--o{ BORROWS : receives
    BORROWS ||--o| INSPECTIONS : records
    USERS ||--o| WALLETS : owns
    WALLETS ||--o{ WALLET_JOURNAL : tracks
    BORROWS o|--o{ WALLET_JOURNAL : references
    WALLET_JOURNAL ||--|{ WALLET_POSTINGS : balances
```

## REST endpoints

All routes below are under /api/v1. Protected requests use Authorization with a Bearer token.

| Route | Operations | Access |
|---|---|---|
| /auth/register, /auth/login | POST | Public |
| /auth/me, /auth/logout | GET, POST respectively | Signed in |
| /auth/sellers | POST | Admin |
| /partners, /partners/{id} | List, create, read, update, deactivate | Admin |
| /container-types, /container-types/{id} | List, create, read, update, delete | Public reads, admin writes |
| /containers, /containers/{id} | List, create, read, update, retire | Signed-in reads, admin writes |
| /containers/qr/{uuid}, /containers/{id}/qr.png | Resolve QR ID, download PNG | Signed in |
| /borrows/issue, /borrows/return, /borrows/lost, /borrows/sanitize, /borrows/repair | POST | Seller at the relevant partner |
| /borrows/history | GET | Buyer’s own history, seller’s partner history, or admin |
| /inspections, /inspections/borrow/{id} | POST, GET respectively | Seller submits, inspector or admin reads |
| /wallets/balance, /wallets/transactions | GET | Buyer |
| /wallets/top-up | POST with an amount | Buyer |
| /wallets/transactions/{buyer} | GET | Admin |

## Tests and release

Use Java 21 and Maven 3.9+. Run `mvn test` for unit tests. For `mvn verify`, start a disposable PostgreSQL 16 database with an empty schema and set TEST_DB_URL (JDBC URL), TEST_DB_USER, and TEST_DB_PASSWORD. Flyway applies the schema. The test credentials and database must be separate from a deployed environment.

GitHub Actions starts PostgreSQL and runs Maven verify for pull requests targeting develop or main and pushes to those branches. Require the verify status check and at least one review on main. Use feature PRs into develop and a reviewed develop-to-main release PR.

In Render, create a PostgreSQL database and a Docker web service connected to main, turn off automatic deploys in the web service, and set DB_URL (the internal JDBC URL), DB_USER, DB_PASSWORD, JWT_SECRET, ADMIN_EMAIL and ADMIN_PASSWORD. Add the service deploy hook as RENDER_DEPLOY_HOOK in the GitHub production environment. CI requests deployment of the verified main commit. Check the deployment status in Render and hit /actuator/health on the public URL before submitting.
