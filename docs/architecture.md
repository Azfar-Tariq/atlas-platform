# Atlas architecture

## Boundaries

Atlas runs one Spring Boot application against one PostgreSQL database. The Next.js client uses the existing bearer-token API client. Identity, organization membership and projects retain their JPA entities. Workflow operations use Spring JDBC inside the same transaction manager. The SQL makes tenant predicates, composite foreign keys, idempotent inserts and row locks visible in code review.

| Responsibility | Owning code | Contract |
| --- | --- | --- |
| Identity | AuthService, JwtAuthenticationFilter | Registration establishes an owner membership. Login chooses the earliest active membership in an active organization. A signed JWT identifies the user and a default organization for legacy endpoints. Access tokens also identify a live server-side session. Refresh rotates its opaque credential. |
| Membership and roles | WorkspaceAccess, MembershipService | Every workspace command resolves the selected organization and authenticated user against active organization, user and membership records. Owners issue invitations, remove memberships, and transfer ownership. |
| Definitions | Workflow.Definition, WorkspaceService.publish | A published record contains a name, ordered typed fields and ordered approval stages. Definitions are immutable through the API. Publishing a different definition creates a new ID. |
| Requests and decisions | Workflow, WorkspaceService | The server validates answers against the stored definition and owns the transition rules. The client sends a decision and the stage it displayed. |
| Audit and notifications | workspace_events, workspace dashboard | The write and its audit event commit in one transaction. Activity displays the latest 100 organization events. The dashboard derives requester updates from these events and reviewer notifications from pending work. |
| Client | WorkspaceBoard, WorkspaceForms, lib/api/workspace.ts | The authenticated user chooses from their own organizations. Switching remounts the workspace, including forms and cached state. The UI presents only the actions permitted for its loaded role. The server authorizes every command independently. |

## State transitions

| Current state | Command and guard | Next state | Audit event |
| --- | --- | --- | --- |
| New | Non-viewer submits valid answers and each stage has an eligible reviewer other than the requester | PENDING, stage 0 | SUBMITTED |
| PENDING | An eligible reviewer approves the current non-final stage | PENDING, stage + 1 | STAGE_APPROVED |
| PENDING | An eligible reviewer approves the final stage | APPROVED | APPROVED |
| PENDING | An eligible reviewer rejects with a reason | REJECTED | REJECTED |
| Terminal, or stage differs from the displayed stage | Any decision | Conflict, no write | None |

Owners can review any stage. Admins can review admin stages. The requester cannot decide their own request. A single eligible reviewer can act on successive stages. Submission rolls back if any stage lacks an eligible reviewer. A workflow requiring an owner therefore needs an eligible owner other than the requester to finish. An owner-only workspace needs a second account to demonstrate submission and review.

Each submission carries a client-generated UUID. Repeating the same key, actor, organization, definition and answers returns the existing request. Reusing the key for different data returns a conflict. Writes hold shared locks on the actor, membership and organization until commit. Review takes a PostgreSQL row lock, rechecks the stage and state, and appends its audit event before commit. Simultaneous decisions for one stage yield one transition.

## Isolation and visibility

Organization identifiers in the workspace URL select a resource. Signed identity and current database membership grant access. A person can move between workspaces they belong to without another login. Nonmembers receive 404. An active member attempting a restricted action gets 403. Invalid form data gives 400 and stale decisions give 409.

Every workflow query anchors on organization ID. Composite foreign keys keep request definitions, requesters and audit references in the same organization. The organization directory is membership-scoped. Individual profile lookup is limited to the default organization and returns membership information for that organization only. The current-user response contains the caller's own active memberships.

All active members, including viewers, can see their organization's requests, answers and recent audit events. This is a shared operations queue. Confidential HR cases require a narrower per-request visibility policy before adoption. The database role used for migrations can modify tables directly. Production DB privileges and independently retained audit records are separate operational decisions.

## Membership lifecycle

Invitation issuance sends a 48-hour random code by SMTP and stores its SHA-256 digest. The response and audit entry contain the invitation ID. A replacement for the same workspace and exact address supersedes the previous code. SMTP runs with bounded timeouts inside the invitation transaction. Delivery failure returns 503 and rolls the change back. If SMTP accepts a message but database commit fails, its code cannot be redeemed. An owner can send a fresh invitation. The original direct-add endpoint returns 410.

A signed-in recipient posts `{"code":"…"}` to `/api/v1/invitations/accept`. The server checks the exact account email, active account, active organization and unexpired digest. It consumes the invitation, verifies the mailbox, activates the membership and writes its audit event in one transaction. An explicitly removed membership can rejoin with a fresh invitation. A suspended membership cannot. Active accounts with no memberships can sign in to accept an invitation; their access token has no default organization and their workspace directory is empty.

Membership changes take an exclusive organization row lock. Commands that rely on a membership take a shared organization lock first. This orders enrollment, removal and transfer against submissions and reviews. Removal marks a membership DELETED and keeps its row for historical references. Transfer promotes the successor and sets the outgoing owner to ADMIN. Removed users lose workspace access on their next API request, including with a previously issued token. Removal must leave an active owner. Both removal and transfer must leave an eligible non-requester for every remaining stage of every pending request or the entire change rolls back.

## Browser sessions

Register and login accept JSON and return an access token, a numeric session ID, the expiry interval and a user profile. The browser holds the bearer token in tab memory. A host-only HttpOnly cookie named `atlas_refresh` is scoped to `/api/v1/auth`, uses SameSite=Strict and has a 30-day sliding expiry. The default configuration sets Secure. The browser and API must be same-site, with one exact browser origin configured for credentialed CORS. Use HTTPS outside local development.

On reload the client posts to `/api/v1/auth/refresh` with the cookie. A database row lock serializes renewal. PostgreSQL stores SHA-256 digests of the high-entropy credential and its separate revocation key. A successful refresh replaces the credential digest. Only its current value can renew. The stable key lets a logout racing with refresh still delete the same row. Both refresh and logout require `X-Atlas-Session: 1`; a cross-origin browser must pass a CORS preflight to send that header. Protected resource endpoints accept the bearer token.

Every bearer-authenticated request checks the session ID, account ID, account status and session expiry against the database. Logout deletes the session and expires the browser cookie. Requests authenticated before the deletion can finish. A new login in the same browser replaces its prior session after successful authentication. Other devices keep their sessions. The client uses a per-tab renewal promise and Web Locks where available. A non-secret session ID signals login and logout to other tabs. Retrying a protected call requires the same session ID.

### Upgrading existing installations

V4 hashes existing refresh tokens in place. Stop older API instances before applying V4 because they write to the former token column. Release the API and frontend together. Access tokens issued before V4 lack a session ID and require renewal. On first load, the new client can submit its previous UUID refresh token in JSON with the session header. A successful exchange sets the cookie, generates a new revocation key and removes the old browser tokens. A rejected exchange clears unusable local credentials and requires sign-in. An interrupted network request leaves the legacy credential available for retry. API clients must retain the Set-Cookie response in a cookie jar for later renewal and logout.

## HTTP contract

All routes below are relative to `/api/v1/workspaces/{organizationId}` and require bearer authentication. Mutation responses contain the numeric ID.

| Method and path | Input | Result |
| --- | --- | --- |
| GET / | None | Role, definitions, requests, members, recent audit events |
| POST /invitations | Exact email address and ADMIN, MEMBER or VIEWER role | Invitation ID, code delivered by email |
| DELETE /members/{userId} | Owner command | Removed user ID |
| POST /members/{userId}/ownership | Owner command | New owner user ID |
| POST /definitions | Title, up to 16 labeled text/number/date fields and 1–8 ADMIN/OWNER stages | Immutable definition ID |
| POST /requests | Definition ID, submission UUID, map from exact field labels to string values | Request ID |
| POST /requests/{id}/decisions | APPROVE or REJECT, zero-based expected stage, note | Request ID |

Flyway V1 owns identity and membership, V2 owns the existing project table and V3 owns workflow tables. V4 migrates session credential storage and V5 adds workspace invitations. The local demo profile creates both demo accounts and their known shared membership in one transaction, uses the workflow services to create sample requests, and records completion. Demo seeding requires no invitation email. A database advisory lock serializes concurrent demo initialization.
