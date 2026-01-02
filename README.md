# SaaS Starter

A production-ready, multi-tenant SaaS application starter built with modern technologies and best practices.

## Tech Stack

### Frontend
- **Next.js 13+** (App Router)
- **TypeScript**
- **Tailwind CSS**
- **shadcn/ui** components
- React Context for state management

### Backend
- **Java 21**
- **Spring Boot 3.2**
- **Spring Security** with JWT authentication
- **PostgreSQL** database
- **Flyway** for database migrations
- **Maven** for dependency management

### DevOps
- **Docker** & Docker Compose
- **GitHub Actions** for CI/CD
- Multi-environment configuration

## Features

- Multi-tenant organization-based architecture
- JWT-based authentication with refresh tokens
- Role-based access control (OWNER, ADMIN, MEMBER, VIEWER)
- Protected routes and API endpoints
- Clean architecture with separation of concerns
- Global exception handling
- Input validation with Jakarta Validation
- Database migrations with Flyway
- Production-ready Docker setup
- Automated CI pipeline

## Project Structure

```
.
├── backend/                    # Java Spring Boot backend
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/saas/starter/
│   │   │   │   ├── config/    # Security & app configuration
│   │   │   │   ├── controller/ # REST API controllers
│   │   │   │   ├── domain/     # JPA entities
│   │   │   │   ├── dto/        # Data Transfer Objects
│   │   │   │   ├── exception/  # Custom exceptions & handlers
│   │   │   │   ├── repository/ # JPA repositories
│   │   │   │   ├── security/   # JWT & auth components
│   │   │   │   └── service/    # Business logic
│   │   │   └── resources/
│   │   │       ├── db/migration/ # Flyway migrations
│   │   │       └── application.yml
│   │   └── test/              # Unit & integration tests
│   ├── Dockerfile
│   └── pom.xml
├── app/                        # Next.js pages
│   ├── (auth)/                # Auth routes (login, register)
│   └── (dashboard)/           # Protected dashboard routes
├── components/                 # React components
│   ├── auth/                  # Auth-specific components
│   └── ui/                    # shadcn/ui components
├── contexts/                   # React contexts
│   └── AuthContext.tsx
├── lib/                        # Utilities
│   └── api/                   # API client abstraction
├── docker-compose.yml
└── .github/workflows/         # CI/CD pipelines
```

## Getting Started

### Prerequisites

- **Node.js 20+**
- **Java 21**
- **PostgreSQL 16+** (or use Docker Compose)
- **Maven 3.8+**
- **Docker** & Docker Compose (optional, for containerized development)

### Quick Start with Docker Compose

The easiest way to run the entire stack:

```bash
# Clone the repository
git clone <your-repo-url>
cd saas-starter

# Copy environment files
cp .env.local.example .env.local
cp backend/.env.example backend/.env

# Start all services
docker-compose up --build

# Access the application
# Frontend: http://localhost:3000
# Backend API: http://localhost:8080
# Database: localhost:5432
```

### Local Development Setup

#### 1. Database Setup

Start PostgreSQL (or use Docker):

```bash
docker run --name postgres \
  -e POSTGRES_DB=saas_starter \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 \
  -d postgres:16-alpine
```

#### 2. Backend Setup

```bash
cd backend

# Copy and configure environment variables
cp .env.example .env
# Edit .env with your configuration

# Build and run
mvn clean install
mvn spring-boot:run

# Or use the Maven wrapper
./mvnw spring-boot:run
```

The backend will be available at `http://localhost:8080`.

#### 3. Frontend Setup

```bash
# In the project root
npm install

# Copy and configure environment variables
cp .env.local.example .env.local

# Start the development server
npm run dev
```

The frontend will be available at `http://localhost:3000`.

## Environment Variables

### Backend (.env)

```bash
DB_HOST=localhost
DB_PORT=5432
DB_NAME=saas_starter
DB_USER=postgres
DB_PASSWORD=postgres

JWT_SECRET=your-256-bit-secret-key-change-this-in-production
JWT_EXPIRATION=3600000  # 1 hour in milliseconds

SERVER_PORT=8080
```

### Frontend (.env.local)

```bash
NEXT_PUBLIC_API_URL=http://localhost:8080/api/v1
```

## API Documentation

### Authentication Endpoints

#### Register
```http
POST /api/v1/auth/register
Content-Type: application/json

{
  "email": "user@example.com",
  "password": "SecurePass123",
  "firstName": "John",
  "lastName": "Doe",
  "organizationName": "My Company" // Optional
}
```

#### Login
```http
POST /api/v1/auth/login
Content-Type: application/json

{
  "email": "user@example.com",
  "password": "SecurePass123"
}
```

#### Refresh Token
```http
POST /api/v1/auth/refresh
Content-Type: application/json

{
  "refreshToken": "your-refresh-token"
}
```

### Protected Endpoints

All protected endpoints require an Authorization header:

```http
Authorization: Bearer <access-token>
```

#### Get Current User
```http
GET /api/v1/users/me
```

#### Get Organizations
```http
GET /api/v1/organizations
```

## Database Schema

### Users Table
- `id` - Primary key
- `email` - Unique email address
- `password_hash` - Bcrypt hashed password
- `first_name`, `last_name` - User details
- `status` - Account status (ACTIVE, INACTIVE, SUSPENDED, DELETED)
- `email_verified` - Email verification status

### Organizations Table
- `id` - Primary key
- `name` - Organization name
- `slug` - Unique URL-friendly identifier
- `status` - Organization status

### Organization Members Table
- Links users to organizations
- `role` - OWNER, ADMIN, MEMBER, VIEWER
- `status` - Membership status

## Testing

### Backend Tests

```bash
cd backend
mvn test
```

### Frontend Tests

```bash
npm run typecheck  # TypeScript validation
npm run lint       # ESLint
npm run build      # Production build test
```

## Deployment

### Docker Production Build

```bash
# Build all services
docker-compose build

# Deploy
docker-compose up -d
```

### Environment-Specific Configurations

The application supports multiple profiles:

- `dev` - Development
- `prod` - Production
- `test` - Testing

Set via `SPRING_PROFILES_ACTIVE` environment variable.

## Security Considerations

1. **JWT Secret**: Always use a strong, randomly generated secret in production
2. **HTTPS**: Enable HTTPS in production environments
3. **CORS**: Configure appropriate CORS origins in SecurityConfig.java
4. **Rate Limiting**: Consider adding rate limiting for auth endpoints
5. **Environment Variables**: Never commit secrets to version control

## Multi-Tenancy

This starter implements organization-based multi-tenancy:

- Each user can belong to multiple organizations
- Each organization has its own set of members with roles
- Data isolation is enforced at the application level
- Future: Can be extended to schema-based or database-based isolation

## Extending the Starter

### Adding a New Entity

1. Create JPA entity in `backend/src/main/java/.../domain/`
2. Create repository interface in `repository/`
3. Create DTOs in `dto/`
4. Implement service in `service/`
5. Create controller in `controller/`
6. Add database migration in `resources/db/migration/`

### Adding Frontend Pages

1. Create page in `app/` following Next.js App Router conventions
2. Use `ProtectedRoute` wrapper for authenticated pages
3. Use `useAuth()` hook to access user data
4. Call API using `apiClient` from `lib/api/`

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Run tests
5. Submit a pull request

## License

MIT License - feel free to use this starter for your projects.

## Support

For issues and questions, please open a GitHub issue.
