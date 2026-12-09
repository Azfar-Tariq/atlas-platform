# Working in Atlas Platform

Ask for permission before changing files. Prefer explaining a solution until the user authorizes implementation. Keep responses formal and correct technical assumptions when evidence warrants it. Run builds when requested or explicitly authorized.

Preserve existing local work. The Java backend and Next.js frontend form one product. Keep migrations forward-only and changes scoped to the feature. Open the architecture and progress documents before changing authorization or workflow semantics.

Use a disposable PostgreSQL database for integration tests. Browser tests create accounts and requests. Keep local environment files, test artifacts and token values out of version control. Do not deploy, push, or change other projects without permission.

For session changes, exercise both a fresh database and an upgrade from the previous schema. Check browser reload and logout across tabs as well as server rejection of revoked credentials.

For membership changes, test invitation delivery against an isolated SMTP inbox. Exercise revocation with an existing session and concurrent ownership changes against PostgreSQL.
