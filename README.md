# Atlas Platform

Atlas is an organization-based workspace for internal requests and approvals. It extends the Next.js and Spring Boot starter with configurable forms, sequential review, an organization request queue and a transactionally recorded activity feed.

## Run locally

For a fresh local Compose database, run these commands from the repository root with Node.js and Docker Compose installed.

```sh
node scripts/local-env.cjs
docker compose --env-file .env.atlas up --build -d
```

Open [Atlas](http://localhost:3000). The generated, ignored `.env.atlas` holds the local signing key, database password and demo password. The generator creates a new file and stops if it already exists. Reuse the existing file on subsequent starts. An existing PostgreSQL volume needs the password with which that volume was initialized.

## Try the purchase workflow

1. Sign in as `mara@northline.example` with the generated `ATLAS_DEMO_PASSWORD`. Northline Operations has a pending label printer purchase and an approved monitor.
2. Expand the pending request, inspect its answers, and approve it or enter a reason and reject it. Activity shows the actor, decision and time.
3. Sign in as `eli@fieldwork.example` with the same local demo password. Select Northline Operations to see updates and submit another purchase. Select Fieldwork Studio to see its separate queue.

Owners can email invitations, remove members, and transfer ownership. Recipients enter a single-use code after signing in with the invited address. Owners and admins can publish definitions. Text, number and date fields support required and optional answers. Approval stages can require an admin or an owner. Viewers have read-only access. New registrations create an owner workspace.

## Engineering references

- [Changelog and upgrade notes](CHANGELOG.md)
- [Project map](PROJECT_STRUCTURE.md)
- [Quick start and test commands](QUICKSTART.md)
- [Domain boundaries, transition table, tenant policy and API](docs/architecture.md)
- [Repository audit, verification and remaining milestones](docs/progress.md)
- [Contributor instructions](AGENTS.md)

The backend uses Java 21, Spring Boot, JPA, Spring JDBC, Flyway and PostgreSQL. The frontend uses Next.js App Router, TypeScript, Tailwind and shadcn/ui. GitHub Actions is configured to build the applications, run the PostgreSQL suite, exercise the browser journeys and build the container images.
