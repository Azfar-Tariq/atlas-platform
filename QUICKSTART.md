# Local setup and verification

## Docker Compose

Use Node.js 22 and Docker Compose with a running Linux container engine. From a fresh checkout run the following commands.

```sh
node scripts/local-env.cjs
docker compose --env-file .env.atlas config --quiet
docker compose --env-file .env.atlas up --build -d
docker compose --env-file .env.atlas ps
```

The frontend is at [localhost:3000](http://localhost:3000) and the API health endpoint is at [localhost:8081/actuator/health](http://localhost:8081/actuator/health). The database listens on the host loopback interface at port 5432. The demo accounts and walkthrough appear in the [README](README.md). To use an empty workspace, set `SPRING_PROFILES_ACTIVE=dev` before first startup. Restarting the demo profile reuses its existing data.

```sh
docker compose --env-file .env.atlas down
```

This stops the services and retains the database volume. Keep its existing DB_PASSWORD when updating a local installation. Container health and logs are available through Compose. Keep environment files private.

## Trying a membership invitation

Open **Members** as the workspace owner. Enter an email address, choose a role and send the invitation. In the local Compose stack, open [the Mailpit inbox](http://localhost:8025) to read the delivered code. In another browser profile, register or sign in using that exact email address. Expand **Join a workspace** on the dashboard and paste the code. The recipient enters the workspace with the selected role. Reissuing an invitation replaces the previous code.

From **Members**, an owner can remove an account or transfer ownership to another active member. Transferring makes the previous owner an admin. Removing a member preserves their existing requests and audit entries.

## Native development

Use a JDK 21, Maven, PostgreSQL and Node.js 22. Create a database owned by the development user. Set DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD and JWT_SECRET in the backend process environment. Use a random key of at least 32 bytes. To seed the demonstration set SPRING_PROFILES_ACTIVE to demo and ATLAS_DEMO_PASSWORD to a local password of at least 12 characters and at most 72 UTF-8 bytes.

For native invitation delivery, run Mailpit locally with its SMTP listener on loopback port 1025 and its inbox on loopback port 8025. For example, run `mailpit --smtp 127.0.0.1:1025 --listen 127.0.0.1:8025`. The API reads ATLAS_SMTP_HOST and ATLAS_SMTP_PORT. ATLAS_MAIL_FROM sets the sender. Spring Boot's standard mail authentication and TLS settings apply for an authenticated relay. Browser tests read delivered messages through ATLAS_MAILPIT_URL, which defaults to http://localhost:8025. Use a disposable local inbox for these tests. [Mailpit API reference](https://mailpit.axllent.org/docs/api-v1/)

From the root in two terminals run the following commands.

```sh
mvn -f backend/pom.xml spring-boot:run
```

```sh
npm ci
npm run dev
```

Flyway creates the application schema before JPA validates it. The browser client defaults to http://localhost:8081/api/v1. For a different URL set NEXT_PUBLIC_API_URL before building Next.js. Set ATLAS_WEB_ORIGIN to the exact frontend origin if it differs from http://localhost:3000. Use the same hostname for both local URLs. For native HTTP development set ATLAS_COOKIE_SECURE=false on the API or use the dev profile. Use same-site HTTPS URLs and secure cookies for a hosted installation.

## Backend verification

Use a dedicated disposable PostgreSQL database. The suite creates unique accounts, publishes definitions and leaves test rows in that database. Set ATLAS_TEST_DB_URL to its full JDBC URL and set ATLAS_TEST_DB_USER and ATLAS_TEST_DB_PASSWORD. For example, the URL may be `jdbc:postgresql://127.0.0.1:5432/atlas_verify`. Run from the repository root.

```sh
mvn -f backend/pom.xml verify
```

Inspect the WorkspaceIntegrationTest result for zero skipped tests. Without the test URL, only the original H2/JWT/filter checks run. CI supplies the database variables. Use a fresh database when verifying the migration chain from scratch.

## Browser verification

Run the stack against a disposable database. The browser tests create real accounts and request data using the running API. Install dependencies and Chromium on the host, then run the checks.

```sh
npm ci
npm run typecheck
npm run lint
npm run build
npx playwright install chromium
npm test
```

Build the frontend before starting the server when using the same checkout for both. The local browser tests default to the frontend on port 3000 and the API on port 8081. ATLAS_WEB_URL and ATLAS_API_URL can override these addresses. ATLAS_BROWSER_CHANNEL=msedge selects a locally installed Edge browser. The mobile project exercises a Chromium device viewport.

## Troubleshooting

- If the frontend cannot connect, verify the API health endpoint and that the page was opened at localhost:3000. A different hostname is a different CORS origin.
- If the API cannot authenticate to an existing volume, supply its original database password. Changing the Compose variable alone does not rotate the database role password.
- If the form has no eligible reviewer, invite a different reviewer with the required role and have them accept or use the two demo accounts. The requester cannot review their own submission.
