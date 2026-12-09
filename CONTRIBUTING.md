# Contributing to Atlas Platform

Use the [local setup and verification guide](QUICKSTART.md) for PostgreSQL integration tests and browser journeys.

## Development Setup

1. Fork the repository
2. Clone your fork
3. Install dependencies (both frontend and backend)
4. Create a feature branch
5. Make your changes
6. Test your changes
7. Submit a pull request

## Code Style

### Backend (Java)
- Follow standard Java naming conventions
- Use constructor injection
- Keep methods small and focused
- Write meaningful variable names
- Add JavaDoc for public APIs

### Frontend (TypeScript/React)
- Use functional components
- Follow React Hooks best practices
- Use TypeScript for type safety
- Keep components small and reusable
- Use meaningful prop names

## Commit Messages

Use conventional commit format:

```
type(scope): subject

body (optional)
```

Types:
- `feat`: New feature
- `fix`: Bug fix
- `docs`: Documentation changes
- `style`: Code style changes (formatting, etc.)
- `refactor`: Code refactoring
- `test`: Adding or updating tests
- `chore`: Maintenance tasks

Examples:
```
feat(auth): add password reset functionality
fix(api): handle null pointer in user service
docs(readme): update installation instructions
```

## Pull Request Process

1. Update documentation if needed
2. Add tests for new features
3. Ensure all tests pass
4. Document user-visible changes in the [changelog](CHANGELOG.md)
5. Request review from maintainers

## Testing

### Backend Tests
```bash
cd backend
mvn test
```

### Frontend Tests
```bash
npm run typecheck
npm run lint
npm run build
```

## Questions?

Open an issue for discussion before starting major changes.
