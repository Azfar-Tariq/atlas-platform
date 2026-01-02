# Quick Start Guide

Get the SaaS Starter running in under 5 minutes.

## Option 1: Docker Compose (Recommended)

```bash
# Clone the repo
git clone <your-repo>
cd saas-starter

# Start everything
docker-compose up --build

# Access:
# - Frontend: http://localhost:3000
# - Backend API: http://localhost:8080
# - Database: localhost:5432
```

That's it! The app is running with all services.

## Option 2: Local Development

### 1. Start Database

```bash
docker run --name postgres \
  -e POSTGRES_DB=saas_starter \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 \
  -d postgres:16-alpine
```

### 2. Start Backend

```bash
cd backend
cp .env.example .env
mvn spring-boot:run
```

Backend runs at `http://localhost:8080`

### 3. Start Frontend

```bash
# In project root
cp .env.local.example .env.local
npm install
npm run dev
```

Frontend runs at `http://localhost:3000`

## First Steps

1. Open `http://localhost:3000`
2. Click "Sign up"
3. Fill the registration form:
   - Email: your@email.com
   - Password: (at least 8 characters)
   - First/Last Name
   - Organization Name (optional)
4. Click "Create Account"
5. You'll be redirected to the dashboard

## Testing the API

```bash
# Register a user
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "test@example.com",
    "password": "password123",
    "firstName": "John",
    "lastName": "Doe",
    "organizationName": "My Company"
  }'

# Login
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "test@example.com",
    "password": "password123"
  }'

# Use the accessToken from response for authenticated requests
curl -X GET http://localhost:8080/api/v1/users/me \
  -H "Authorization: Bearer YOUR_ACCESS_TOKEN"
```

## Next Steps

- Read the full [README.md](README.md) for detailed documentation
- Check [backend/README.md](backend/README.md) for backend specifics
- Explore the API endpoints
- Start building your features!

## Troubleshooting

**Frontend can't connect to backend**
- Check backend is running on port 8080
- Verify `NEXT_PUBLIC_API_URL` in `.env.local`

**Database connection failed**
- Ensure PostgreSQL is running
- Check credentials in backend `.env`
- Verify database exists

**Port already in use**
- Change ports in docker-compose.yml or .env files
- Kill processes using the ports

## Need Help?

Open an issue on GitHub with:
- What you tried
- What happened
- Error messages (if any)
- Your environment (OS, Node version, Java version)
