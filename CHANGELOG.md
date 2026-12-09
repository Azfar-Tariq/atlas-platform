# Atlas Platform changelog

## Unreleased

### Workspace workflows

- Organizations can publish dynamic forms with ordered approval stages. Members can submit requests, and eligible reviewers can approve a stage or reject a request with a reason.
- The dashboard shows the selected organization's queue, recent audit events and requester updates. Request submission and each review decision commit with their audit events.
- Owners can invite, remove and transfer ownership to members. Removal preserves request history. A transfer makes the former owner an administrator.

### API and migration changes

- Authenticated browser sessions now use an in-memory access token and an HttpOnly refresh cookie. Clients renewing or ending a session must retain the cookie and send the session header. Stop old API instances before applying Flyway V4 and release the updated browser client with the API. The [session upgrade guide](docs/architecture.md#upgrading-existing-installations) covers the one-time exchange for existing users.
- Flyway V5 adds workspace invitations. The former direct-add endpoint returns HTTP 410. Owners issue invitations and recipients accept through their authenticated account. See the [membership contract](docs/architecture.md#membership-lifecycle).

### Local development

The demo includes two organizations and both pending and completed purchases. Compose includes a local SMTP inbox for invitation delivery. The [quick start](QUICKSTART.md) covers setup and tests. Test counts, upgrade rehearsals and outstanding verification are recorded in the [progress document](docs/progress.md).
