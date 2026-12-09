# Backend - Java Spring Boot

Spring Boot backend for Atlas. The [architecture](../docs/architecture.md) describes workflow transitions, permissions and endpoints. The [quick start](../QUICKSTART.md) specifies the required database and signing configuration.

## Technology Stack

- **Java 21**
- **Spring Boot 4.2.0**
- **Spring Security** with JWT
- **Spring Data JPA**
- **PostgreSQL**
- **Flyway** for migrations
- **Maven**

## Project Structure

```
src/
├── main/
│   ├── java/com/saas/starter/
│   │   ├── config/            # Configuration classes
│   │   │   └── SecurityConfig.java
│   │   ├── controller/         # REST controllers
│   │   │   ├── AuthController.java
│   │   │   ├── UserController.java
│   │   │   └── OrganizationController.java
│   │   ├── domain/             # JPA entities
│   │   │   ├── User.java
│   │   │   ├── Organization.java
│   │   │   ├── OrganizationMember.java
│   │   │   └── RefreshToken.java
│   │   ├── dto/                # Data Transfer Objects
│   │   ├── exception/          # Exception handling
│   │   │   └── GlobalExceptionHandler.java
│   │   ├── repository/         # JPA repositories
│   │   ├── security/           # Security components
│   │   │   ├── JwtTokenProvider.java
│   │   │   ├── JwtAuthenticationFilter.java
│   │   │   ├── UserPrincipal.java
│   │   │   └── CustomUserDetailsService.java
│   │   └── service/            # Business logic
│   │       ├── AuthService.java
│   │       ├── UserService.java
│   │       └── OrganizationService.java
│   └── resources/
│       ├── db/migration/       # Flyway SQL migrations
│       ├── application.yml     # Main configuration
│       ├── application-dev.yml
│       └── application-prod.yml
└── test/                       # Unit and integration tests
```

## Running the Application

### Using Maven

```bash
# Development mode
mvn spring-boot:run

# With specific profile
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

### Using Docker

Run the stack from the repository root using the [Compose runbook](../QUICKSTART.md). The browser reaches the API on port 8081.

## Configuration

### Application Profiles

- **default**: Base configuration
- **dev**: Development with detailed logging
- **prod**: Production with minimal logging
- **test**: Testing configuration

### Key Configuration Properties

```yaml
# Database
spring.datasource.url: Database connection URL
spring.datasource.username: Database username
spring.datasource.password: Database password

# JPA
spring.jpa.hibernate.ddl-auto: validate (Flyway manages schema)

# JWT
app.jwt.secret: Secret key for JWT signing
app.jwt.access-token-expiration-ms: Token expiration time
```

## API Endpoints

### Public Endpoints

- `POST /api/v1/auth/register` - Register new user
- `POST /api/v1/auth/login` - Login
- `POST /api/v1/auth/refresh` - Rotate the cookie and issue an access token. Send the session cookie and `X-Atlas-Session: 1`.
- `POST /api/v1/auth/logout` - Send the same cookie and header to revoke the session. Returns 204 and expires the cookie.

### Registration validation and conflicts

`POST /api/v1/auth/register` requires a valid email (at most 255 characters), first and last
names (each at most 100 characters), and a password of at least 8 characters fitting within
72 UTF-8 bytes. The optional organization name accepts up to 255 characters, matching the
database. Omitting it or providing a blank value retains the generated workspace name.
Email matching remains exact and case-sensitive; registration does not normalize addresses.

Length validation returns HTTP 400 using the existing response fields `status`, `message`,
`timestamp` and field-specific `errors`. The existing password byte-limit check still returns
its ordinary HTTP 400 error. A duplicate email returns HTTP 409 with the message
`Email already registered`, including when concurrent requests pass the initial availability
check. Conflict responses use the existing `status`, `message` and `timestamp` fields.

Reusing an organization name normally allocates the next available slug suffix. If concurrent
registrations choose the same available slug, PostgreSQL accepts one and rolls back the other
registration in full. The unsuccessful request returns HTTP 409 with
`Organization address already registered. Retry registration.` A new request then reevaluates
availability and can allocate the suffix. No retry occurs inside an aborted transaction.
Failed registrations do not replace the browser's existing session or issue a new cookie.
Successful registrations retain HTTP 200, the existing authentication response and refresh cookie.

Only PostgreSQL unique violations for the V1 email and slug constraints receive this conflict
mapping. Other integrity failures remain generic HTTP 500 errors. Unexpected errors are logged
with bounded exception types and stack locations, excluding exception messages, SQL, request
content, credentials and raw throwables. Clients receive no diagnostic stack or driver details.

### Protected Endpoints

- `GET /api/v1/users/me` - Get current user
- `GET /api/v1/users/{id}` - Get user by ID
- `GET /api/v1/organizations` - List organizations
- `GET /api/v1/organizations/{slug}` - Get organization by slug

## Security

### JWT Authentication

- Access tokens expire in 1 hour (configurable)
- Refresh tokens expire in 30 days
- Access tokens use HMAC signatures and a configured signing key
- Passwords are hashed using BCrypt. Registration accepts up to 72 UTF-8 bytes, and login rejects longer input. An account that previously used a longer password may need a password reset.

### CORS Configuration

Set `ATLAS_WEB_ORIGIN` to the exact browser origin, including the scheme and any nonstandard port. The default is `http://localhost:3000`. Serve the browser and API on the same site. For native local HTTP set `ATLAS_COOKIE_SECURE=false`. The dev profile defaults to this local setting. The standard configuration defaults to secure cookies.

## Database Migrations

Flyway automatically runs migrations on startup. Migration files are in:

```
src/main/resources/db/migration/
```

### Creating a New Migration

1. Create a new file: `V{version}__description.sql`
2. Add SQL DDL/DML statements
3. Restart application or run `mvn flyway:migrate`

The workflow feature uses `V3__workflow_workspace.sql`.

## Testing

### Running Tests

```bash
# All tests
mvn test

# Specific test
mvn test -Dtest=TenantPropagationTest

# Integration tests
mvn verify
```

### Test Database

The original suite uses H2. WorkspaceIntegrationTest runs with the three PostgreSQL test variables in the [quick start](../QUICKSTART.md).
RegistrationIntegrationTest uses the same isolated PostgreSQL configuration to exercise real
unique-constraint races, rollback, boundary validation and successful session contracts.
Both integration classes are skipped when `ATLAS_TEST_DB_URL` is absent; an H2-only success
does not verify these guarantees. GlobalExceptionHandlerTest checks HTTP error schemas and
sanitized diagnostic logging without a database.

## Building for Production

### JAR Build

```bash
mvn clean package -DskipTests
java -jar target/starter-0.0.1-SNAPSHOT.jar
```

### Docker Build

```bash
docker build -t saas-starter-backend:1.0.0 .
```

## Performance Considerations

- Database connection pooling is enabled by default
- JPA queries are optimized with fetch strategies
- DTOs prevent over-fetching data
- Indexes are created on frequently queried columns

## Monitoring

Health check endpoint is available at:

```
GET /actuator/health
```

## Troubleshooting

### Common Issues

**Database connection failed**
- Check PostgreSQL is running
- Verify connection credentials
- Ensure database exists

**JWT token invalid**
- Check JWT secret matches between requests
- Verify token hasn't expired
- Ensure Bearer prefix in Authorization header

**Flyway migration failed**
- Check migration SQL syntax
- Verify migration version number
- Review Flyway history: `SELECT * FROM flyway_schema_history;`

## Development Guidelines

1. Follow Spring Boot best practices
2. Use constructor injection over field injection
3. Keep controllers thin, logic in services
4. Write tests for business logic
5. Use DTOs for API responses
6. Handle exceptions globally
7. Validate input data
8. Log important operations

## Production Checklist

- [ ] Change JWT secret to a strong random value
- [ ] Update CORS allowed origins
- [ ] Enable HTTPS
- [ ] Set appropriate log levels
- [ ] Configure database connection pool
- [ ] Set up monitoring and alerting
- [ ] Review security headers
- [ ] Enable rate limiting
- [ ] Configure backup strategy
- [ ] Review and optimize database indexes
