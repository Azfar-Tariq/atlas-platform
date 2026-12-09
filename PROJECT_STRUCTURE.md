# Atlas Platform project map

Atlas runs a Next.js frontend and a Spring Boot modular monolith backed by PostgreSQL. Start with the files below when tracing a change from the browser to the database.

| Concern | Entry points | Responsibility |
| --- | --- | --- |
| Workspace dashboard | [Dashboard page](app/%28dashboard%29/dashboard/page.tsx), [workspace components](components/workspace), [workspace client](lib/api/workspace.ts) | Organization selection, request forms, review, membership and recent activity |
| Browser sessions | [Auth provider](contexts/AuthContext.tsx), [API client](lib/api/client.ts) | Restore the signed-in account, renew the in-memory access token and propagate logout across tabs |
| Server identity and access | [AuthService](backend/src/main/java/com/saas/starter/service/AuthService.java), [security filters](backend/src/main/java/com/saas/starter/security), [WorkspaceAccess](backend/src/main/java/com/saas/starter/workflow/WorkspaceAccess.java) | Issue and revoke sessions, authenticate the caller and check active workspace membership |
| Workflows | [Workflow](backend/src/main/java/com/saas/starter/workflow/Workflow.java), [WorkspaceService](backend/src/main/java/com/saas/starter/workflow/WorkspaceService.java) | Validate typed answers and transitions, serialize decisions and record audit events in the same transaction |
| Membership | [MembershipService](backend/src/main/java/com/saas/starter/workflow/MembershipService.java), [Members panel](components/workspace/MemberPanel.tsx) | Issue and redeem invitations, remove access and transfer ownership |
| Schema and demo | [Flyway migrations](backend/src/main/resources/db/migration), [DemoWorkspace](backend/src/main/java/com/saas/starter/workflow/DemoWorkspace.java) | Apply forward-only schema changes and seed the Northline purchase workflow under the demo profile |
| Verification | [Backend tests](backend/src/test/java/com/saas/starter), [browser journeys](tests/browser/workspace.spec.ts), [CI workflow](.github/workflows/ci.yml) | Exercise tenant boundaries, concurrent commands, session renewal and desktop and mobile workflows |

The [architecture guide](docs/architecture.md) documents the HTTP contracts and state transitions. The [quick start](QUICKSTART.md) covers Compose, native development, disposable PostgreSQL and the local mail inbox. The [progress record](docs/progress.md) distinguishes completed verification from remaining work.
