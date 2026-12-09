# Atlas implementation record

## Audit of the starting checkout

The checkout was on main with uncommitted tenant, project, auth, configuration and test changes. The implementation builds on those files. The starter supplied register/login/refresh endpoints, a protected profile dashboard, organizations, membership records, project creation, Flyway and Compose. The workflow, request, decision, audit, notification and operational dashboard capabilities were absent.

| Priority | Finding at audit | Outcome |
| --- | --- | --- |
| P0 | Organization lookup used findAll or an unrestricted slug. User lookup used a global primary key and serialized memberships. | Scoped directory and profile reads, with negative HTTP tests. |
| P0 | Tenant filtering depended on optional thread context. Project lifecycle callbacks silently accepted mismatches. Roles existed in the schema without command authorization. | Missing-context collection reads fail closed for filtered entities. Project writes enforce the context and check active membership. Workflow commands have explicit membership predicates. |
| P0 | The JWT signing key had a source-level fallback. The request filter accepted users whose account had since been disabled. | Runtime signing key is required. Identity loading rejects inactive accounts. Protected workflow operations recheck live membership. |
| P1 | Optional organization name during registration led to a membership lookup for a newly created account. Token refresh generated another token while leaving the previous one usable. | Registration creates an owner workspace with a generated name if necessary. Refresh consumes the old token under a database lock. |
| P1 | Compose forwarded to a different internal backend port from the application's listening port. Browser API examples targeted another port. The production build fetched a Google font and failed offline. | Compose sets the internal port, the browser uses port 8081, and the UI uses local system typography. |
| P1 | Existing tests exercised H2 or mocked tenant propagation. No migrated PostgreSQL workflow test or frontend journey existed. | Added PostgreSQL MockMvc scenarios and Playwright journeys with real accounts and a running API. |
| P1 | The initial dependency tree used Next.js 13.5.1 and Spring Boot 3.2.0. The npm production dependency audit reported 21 affected packages or package groups, including 2 critical, 15 high and 4 moderate. | The frontend and backend dependency milestones below record both upgrades. Session verification is recorded below. |
| P2 | The starter guides referenced absent setup files and a Maven wrapper. Generated backend output appeared as untracked work. | Added a local environment generator, aligned the runbook and ignored generated output. |

The dependency tree also includes Supabase client code with no imports in the application, and Netlify build configuration for the frontend. Dependency pruning and deployment targeting can be reviewed during the upgrade. At audit time, CORS was tied to localhost and logout only cleared browser storage.

## Independently verifiable milestones

| Order | Milestone | Acceptance check | Status |
| --- | --- | --- | --- |
| 1 | Establish the identity and tenant boundary | Inactive memberships lose access with the same token. Unrelated users cannot read organization or profile data. | Implemented, covered by backend tests |
| 2 | Persist immutable definitions and typed submissions | Migrate an empty PostgreSQL database, publish a form, reject invalid answers, replay a submission without duplicating its audit entry. | Implemented, covered by backend tests |
| 3 | Serialize approvals and record decisions | Two competing decisions for one stage produce a single transition. Rejection is terminal and requires a reason. | Implemented, covered by backend tests |
| 4 | Deliver the working interface | Register or sign in, add a member, publish a definition, submit in the correct workspace, approve and inspect activity on desktop and mobile. | Implemented, browser verification below |
| 5 | Make the demo reproducible | Start the services with fresh local settings, sign into the seeded operations organization and see one pending and one approved purchase. | Implemented, native PostgreSQL/Java/Next stack exercised |
| 6 · P0 before exposure | Upgrade dependencies and harden sessions | Build the upgraded Next/React and Spring Boot stack. Rotate an HttpOnly credential, confirm hashed storage and revoke an already-issued access token at logout. | Implemented, verification below |
| 7 · P1 | Improve membership lifecycle and operating limits | Verify invitations by email, support removal and ownership handoff with a last-owner guard. Add rate limiting, pagination and organization-scoped database privileges. Exercise concurrent revocation and enrollment. | Membership lifecycle implemented; rate limits, pagination and database privileges remain open |
| 8 · P2 | Extend workflow operations in response to product needs | Verify version replacement, reassignment of stranded work, persistent notification read state, delivery retries and audit retention requirements with users. | Open |

## Known limits

The default workspace for legacy project/profile routes comes from the access token. Workspace routes evaluate the explicitly selected organization. Notifications are in-app recent activity and pending review counts. The dashboard fetches the organization's queue together; pagination and read/unread inbox storage remain open. Roles are organization-wide. Workspace invitations verify access to the exact recipient mailbox when redeemed. General signup email verification remains open.

H2 tests remain fast checks for the original persistence and security components. Set the three ATLAS_TEST_DB variables to run the migrated PostgreSQL suite. GitHub Actions sets them explicitly and starts the real API for Playwright. Local verification and hosted CI execution are recorded separately.

## Verification on December 1, 2026

| Check | Observed result |
| --- | --- |
| Java 21 Maven verify | Packaged the Spring Boot JAR. Ten tests passed, including three PostgreSQL integration scenarios, with zero failures, errors or skips. |
| PostgreSQL | Applied Flyway V1–V3 to an isolated PostgreSQL 17 database. Verified same-token membership revocation, organization switching, scoped directory/profile access, refresh rotation, concurrent decisions and terminal states. |
| Frontend | TypeScript, ESLint and the optimized Next.js production build passed. The build generated all seven static pages without fetching a Google font. |
| Browser | Four Playwright journeys passed against the packaged API and production frontend using installed Edge. Approval and rejection each ran on desktop and a mobile viewport. Both included membership, publication, submission, organization switching, activity and requester updates. |
| Demo | Signed in to Northline Operations. Two members, one definition, one approved request and one pending request persisted after a second startup with the demo profile. |
| Local setup | Generated temporary local settings and validated the Compose configuration. The Docker Desktop engine was unavailable, so container image builds, container health checks and the hosted Actions workflow remain unverified in this checkout. |
| Source checks | Git diff whitespace check and internal documentation link checks passed. |

The first browser run exposed a sign-in initialization race. Auth forms now wait for client readiness. A subsequent integration test exposed a default-tenant filter narrowing the account's organization list. The directory now uses an explicit account-scoped query, and the suite checks both authorized memberships.

## Frontend dependency security milestone

The production npm audit dropped from 21 findings (2 critical, 15 high, 4 moderate) to zero. The full lockfile audit, including development tools, also reported zero. These results describe advisories known to npm at verification time.

| Change | Reason |
| --- | --- |
| Next.js 13.5.1 to 16.4.6, React and React DOM 18.2.0 to 19.3.1 | Replaced the unsupported framework line with active LTS. Removed the pinned SWC 13 fallback and preserved standalone output. |
| cross-spawn 7.1.2, Sucrase 3.35.1, PostCSS 8.5.34 and Zod 4.6.7 | Updated the affected process-launch, CSS and validation paths. The Sucrase patch removes the affected transitive glob dependency. |
| React-compatible UI packages and the Next.js ESLint configuration | Kept the existing UI components, moved linting to the ESLint CLI and updated session initialization and carousel subscriptions for the new rules. The frontend Docker stages now use Node.js 22, matching CI. |

A clean npm install succeeded and npm reported a valid dependency tree. Installation still reports upstream deprecation notices for ESLint 9 and Recharts 2. The installed React and import lint plugins declare ESLint 9 compatibility. A Recharts 3 migration is separate chart-component work.

TypeScript, ESLint and the Next.js 16 production build passed. The generated standalone server served all four Playwright journeys against the existing Spring Boot JAR and a disposable PostgreSQL database. Approval and rejection each passed on desktop and mobile, including the audit event and requester notification. Docker image and hosted CI verification remain open.

## Backend dependency upgrade on December 2, 2026

Atlas now runs Spring Boot 4.2.0 on Java 21, using Spring Security 7.2.0, embedded Tomcat 11.0.27, Hibernate 7.4.15.Final and pgJDBC 42.7.14. The backend uses the MVC, MVC test, AspectJ and Flyway starters, with the PostgreSQL database module for Flyway. Application JSON uses Jackson 3.1.8. The final archive also carries Jackson 2.21.8 for dependencies that still use it, including JJWT's Jackson adapter.

| Verification | Spring Boot 3.5.16 checkpoint | Spring Boot 4.2.0 |
| --- | --- | --- |
| Java 21 Maven build and tests | Packaged successfully, 11 tests passed, zero skipped | Packaged successfully, 11 tests passed, zero skipped |
| Database and tenant isolation | Flyway V1–V3 on fresh PostgreSQL 17, scoped reads and concurrent decisions passed | Same checks passed on a separate database. Hibernate selected the H2 and PostgreSQL dialects from each test datasource. |
| Production frontend against the packaged API | Four desktop/mobile approval and rejection journeys passed | All four journeys passed |

The original 3.2.0 JAR registered a test account and issued its tokens. Both newer packages authenticated its stored password and accepted the original access token with the same signing key. The final server also rotated the original refresh token. It loaded a definition and pending request created by 3.2.0, preserved the stored field value, approved the request and recorded the decision in the audit trail. The migration files did not require changes.

Registration now returns 400 for passwords longer than 72 UTF-8 bytes. Login returns 401 for an oversized credential. The regression test exercises a multibyte password exactly at the boundary as well as one byte over it. A legacy account created with a longer password may require a reset.

OSV matched 103 distinct advisory records across 19 of the 75 libraries in the original JAR. A fresh query for all 92 Maven library coordinates in the final JAR returned zero matches. The scan covers the packaged Java libraries. The JDK image, OS packages, build plugins and hosted CI require separate verification. The session milestone below follows this dependency checkpoint.

## Session hardening on December 2, 2026

Flyway V4 stores credential digests. The browser keeps the bearer token in memory and renews through a host-only HttpOnly cookie. Logout revokes the session row and its outstanding access tokens. Other signed-in devices retain access. The architecture document describes the cookie contract and the coordinated V4 upgrade.

The Java 21 Maven build packaged the application and ran 12 tests, including five PostgreSQL integration tests, with zero failures or skips. The suite checked single-use rotation under concurrency, logout with a pre-rotation cookie, sibling-session isolation, hashed storage, expiry, suspended accounts, and rejection of an untrusted browser origin. ESLint, TypeScript and the optimized Next.js production build passed.

All six Playwright journeys passed against the packaged API and standalone frontend in Edge, across desktop and mobile viewports. The approval and rejection journeys covered the existing workflow slice. The session journeys covered simultaneous tab reloads, credential storage, a failed logout followed by a successful retry, and sign-out propagation to the other tab.

A separate upgrade rehearsal used an account issued credentials by the previous packaged API. After V4, Edge exchanged the old refresh credential once, cleared the old browser values, restored the dashboard after reload and signed out. The API rejected the old bearer, the consumed refresh credential and the new bearer after logout. Compose configuration validation passed. The local Docker Desktop Linux engine was unavailable, and hosted CI has not been run.

## Organization membership lifecycle on December 4, 2026

Owners can send a 48-hour invitation, remove a member, or transfer ownership from the Members screen. The outgoing owner becomes an admin. The dashboard accepts invitation codes even for accounts that have lost their last membership. Flyway V5 adds digest-only invitation records and preserves existing memberships, requests, and audit history. The previous immediate-enrollment endpoint returns HTTP 410.

The Java 21 Maven build ran 16 tests with zero failures, errors, or skips. Nine used migrated PostgreSQL. Coverage included mailbox matching, expiration, replacement, one-time acceptance under contention, recovery from SMTP failure, tenant and role checks, removal racing with submission, ownership transfer racing with a second transfer, and rollback when a pending approval would lose its reviewer. TypeScript, ESLint and the optimized Next.js frontend build passed.

The upgrade rehearsal started the V4 application, seeded Northline Operations and issued a session. After the packaged V5 application migrated that database, the original bearer could read both original requests and both members. Edge renewed the V4 browser cookie, reloaded the dashboard and signed out. The API then rejected the old bearer.

All eight Playwright journeys passed against the production frontend, packaged API, PostgreSQL and a local Mailpit SMTP inbox. Desktop and mobile viewport runs each covered approval, rejection, cross-tab logout, ownership transfer and rejoining after removal. The membership journeys used the actual delivered messages. Compose configuration validation passed. Docker image execution, a hosted SMTP relay, and hosted CI remain unverified. Rate limits, queue pagination, and a separate least-privilege runtime database role remain open.
