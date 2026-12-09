export type ApiErrorKind = 'http' | 'network';

export interface ApiErrorOptions {
  kind: ApiErrorKind;
  status?: number | null;
  body?: unknown;
  cause?: unknown;
}

const NETWORK_ERROR_MESSAGE =
  'Network request failed. Check your connection and try again.';

/**
 * A typed failure from the Atlas API.
 *
 * HTTP failures keep the response status and, where available, the parsed
 * error body. Network failures have no status. Callers can distinguish
 * confirmed server rejections (for example 401 or 409) from transport
 * problems without parsing error strings.
 */
export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly status: number | null;
  readonly body: unknown;

  constructor(message: string, options: ApiErrorOptions) {
    super(message, { cause: options.cause });
    this.name = 'ApiError';
    this.kind = options.kind;
    this.status = options.status ?? null;
    this.body = options.body ?? null;
  }

  static fromHttp(status: number, body: unknown): ApiError {
    return new ApiError(messageFromErrorBody(body) ?? `Request failed (HTTP ${status})`, {
      kind: 'http',
      status,
      body,
    });
  }

  static network(cause?: unknown): ApiError {
    return new ApiError(NETWORK_ERROR_MESSAGE, {
      kind: 'network',
      status: null,
      cause,
    });
  }

  get isHttpError(): boolean {
    return this.kind === 'http';
  }

  get isNetworkError(): boolean {
    return this.kind === 'network';
  }

  get isUnauthorized(): boolean {
    return this.status === 401;
  }

  get isForbidden(): boolean {
    return this.status === 403;
  }

  get isNotFound(): boolean {
    return this.status === 404;
  }

  get isConflict(): boolean {
    return this.status === 409;
  }

  get isRateLimited(): boolean {
    return this.status === 429;
  }

  get isServerError(): boolean {
    return this.status !== null && this.status >= 500;
  }

  /**
   * Whether retrying the same request could reasonably succeed: transport
   * failures, request timeouts, rate limiting and server errors. A 401 is
   * handled by the client's renewal path, not by blind retries.
   */
  get isRetryable(): boolean {
    return (
      this.kind === 'network' ||
      this.status === 408 ||
      this.status === 429 ||
      this.isServerError
    );
  }
}

function messageFromErrorBody(body: unknown): string | null {
  if (typeof body !== 'object' || body === null) return null;
  const record = body as Record<string, unknown>;
  for (const key of ['message', 'error'] as const) {
    const value = record[key];
    if (typeof value === 'string' && value.trim() !== '') return value;
  }
  return null;
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

export function isRetryableApiError(error: unknown): boolean {
  return error instanceof ApiError && error.isRetryable;
}
