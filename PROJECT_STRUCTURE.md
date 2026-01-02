# Project Structure Overview

```
saas-starter/
├── .github/
│   └── workflows/
│       └── ci.yml                          # CI/CD pipeline
│
├── app/                                    # Next.js App Router
│   ├── (auth)/                            # Auth route group
│   │   ├── login/
│   │   │   └── page.tsx                   # Login page
│   │   └── register/
│   │       └── page.tsx                   # Registration page
│   ├── (dashboard)/                       # Protected route group
│   │   └── dashboard/
│   │       └── page.tsx                   # Dashboard page
│   ├── globals.css                        # Global styles
│   ├── layout.tsx                         # Root layout with AuthProvider
│   └── page.tsx                           # Root redirect to login
│
├── backend/                                # Java Spring Boot Backend
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/saas/starter/
│   │   │   │   ├── config/
│   │   │   │   │   └── SecurityConfig.java           # Security configuration
│   │   │   │   ├── controller/
│   │   │   │   │   ├── AuthController.java          # Auth endpoints
│   │   │   │   │   ├── OrganizationController.java  # Organization endpoints
│   │   │   │   │   └── UserController.java          # User endpoints
│   │   │   │   ├── domain/
│   │   │   │   │   ├── Organization.java            # Organization entity
│   │   │   │   │   ├── OrganizationMember.java      # Membership entity
│   │   │   │   │   ├── RefreshToken.java            # Refresh token entity
│   │   │   │   │   └── User.java                    # User entity
│   │   │   │   ├── dto/
│   │   │   │   │   ├── AuthRequest.java             # Login DTO
│   │   │   │   │   ├── AuthResponse.java            # Auth response DTO
│   │   │   │   │   ├── MembershipDto.java           # Membership DTO
│   │   │   │   │   ├── OrganizationDto.java         # Organization DTO
│   │   │   │   │   ├── RefreshTokenRequest.java     # Refresh token DTO
│   │   │   │   │   ├── RegisterRequest.java         # Registration DTO
│   │   │   │   │   └── UserDto.java                 # User DTO
│   │   │   │   ├── exception/
│   │   │   │   │   ├── BadRequestException.java     # 400 exception
│   │   │   │   │   ├── GlobalExceptionHandler.java  # Global error handler
│   │   │   │   │   ├── NotFoundException.java       # 404 exception
│   │   │   │   │   └── UnauthorizedException.java   # 401 exception
│   │   │   │   ├── repository/
│   │   │   │   │   ├── OrganizationMemberRepository.java
│   │   │   │   │   ├── OrganizationRepository.java
│   │   │   │   │   ├── RefreshTokenRepository.java
│   │   │   │   │   └── UserRepository.java
│   │   │   │   ├── security/
│   │   │   │   │   ├── CurrentUser.java             # Current user annotation
│   │   │   │   │   ├── CustomUserDetailsService.java
│   │   │   │   │   ├── JwtAuthenticationFilter.java # JWT filter
│   │   │   │   │   ├── JwtTokenProvider.java        # JWT utility
│   │   │   │   │   └── UserPrincipal.java           # User principal
│   │   │   │   ├── service/
│   │   │   │   │   ├── AuthService.java             # Auth business logic
│   │   │   │   │   ├── OrganizationService.java     # Organization logic
│   │   │   │   │   └── UserService.java             # User logic
│   │   │   │   └── SaasStarterApplication.java      # Main application
│   │   │   └── resources/
│   │   │       ├── db/migration/
│   │   │       │   └── V1__initial_schema.sql       # Initial migration
│   │   │       ├── application.yml                   # Main config
│   │   │       ├── application-dev.yml               # Dev config
│   │   │       └── application-prod.yml              # Prod config
│   │   └── test/
│   │       ├── java/com/saas/starter/               # Test classes
│   │       └── resources/
│   │           └── application-test.yml              # Test config
│   ├── .dockerignore
│   ├── .env.example                                  # Environment template
│   ├── .gitignore
│   ├── Dockerfile                                    # Backend Docker image
│   ├── pom.xml                                       # Maven configuration
│   └── README.md                                     # Backend documentation
│
├── components/
│   ├── auth/
│   │   └── ProtectedRoute.tsx                       # Route protection HOC
│   └── ui/                                          # shadcn/ui components
│       ├── button.tsx
│       ├── card.tsx
│       ├── input.tsx
│       ├── label.tsx
│       └── ...                                      # Other UI components
│
├── contexts/
│   └── AuthContext.tsx                              # Authentication context
│
├── lib/
│   ├── api/
│   │   ├── auth.ts                                  # Auth API calls
│   │   └── client.ts                                # Base API client
│   └── utils.ts                                     # Utility functions
│
├── .dockerignore
├── .env.local.example                               # Frontend env template
├── .gitignore
├── components.json                                  # shadcn/ui config
├── CONTRIBUTING.md                                  # Contribution guide
├── docker-compose.yml                               # Docker Compose config
├── Dockerfile.frontend                              # Frontend Docker image
├── next.config.js                                   # Next.js config
├── package.json                                     # Node dependencies
├── PROJECT_STRUCTURE.md                             # This file
├── QUICKSTART.md                                    # Quick start guide
├── README.md                                        # Main documentation
├── tailwind.config.ts                               # Tailwind config
└── tsconfig.json                                    # TypeScript config
```

## Key Files Explained

### Authentication Flow
1. User submits credentials via `app/(auth)/login/page.tsx`
2. Frontend calls `lib/api/auth.ts` → `authApi.login()`
3. API client (`lib/api/client.ts`) sends request to backend
4. Backend `AuthController` receives request
5. `AuthService` validates credentials and generates JWT
6. Frontend stores tokens and updates `AuthContext`
7. Protected routes use `ProtectedRoute` wrapper to check auth state

### Multi-Tenancy
- Organizations are separate entities
- Users can belong to multiple organizations via `OrganizationMember`
- Each membership has a role (OWNER, ADMIN, MEMBER, VIEWER)
- Data isolation is enforced at application level

### Database Management
- Flyway manages schema versions
- Migrations in `backend/src/main/resources/db/migration/`
- Schema automatically created on first run
- Version control for database changes

### API Security
- JWT tokens for authentication
- Refresh tokens for session management
- Spring Security filters all requests
- CORS configured for frontend origin
- Role-based access control ready

## Development Workflow

1. **Backend Development**
   - Modify entities in `domain/`
   - Create migration in `db/migration/`
   - Update repositories, services, controllers
   - Run tests with `mvn test`

2. **Frontend Development**
   - Create pages in `app/`
   - Add components in `components/`
   - Use API via `lib/api/`
   - Update context as needed

3. **Docker Development**
   - Use `docker-compose up` for full stack
   - Individual services can be rebuilt
   - Logs available via `docker-compose logs`

## Important Notes

- Never commit `.env` files
- Always run migrations before deploying
- Keep DTOs separate from entities
- Use proper TypeScript types
- Follow REST API conventions
- Write tests for business logic
