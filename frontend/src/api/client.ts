export interface FieldError {
  field: string;
  message: string;
}

export interface ApiProblem {
  title?: string;
  status?: number;
  detail?: string;
  requestId?: string;
  fieldErrors?: FieldError[];
}

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly problem: ApiProblem,
  ) {
    super(problem.detail || problem.title || `Request failed (${status}).`);
    this.name = 'ApiError';
  }
}

interface ApiRequestOptions extends RequestInit {
  json?: unknown;
}

interface CsrfToken {
  token: string;
  headerName: string;
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T | undefined> {
  const { json, body, headers: suppliedHeaders, ...requestOptions } = options;
  const headers = new Headers(suppliedHeaders);
  headers.set('Accept', 'application/json, application/problem+json');

  if (json !== undefined) {
    headers.set('Content-Type', 'application/json');
  }

  const method = (requestOptions.method || 'GET').toUpperCase();
  if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
    const csrf = await apiRequest<CsrfToken>('/api/auth/csrf', { signal: requestOptions.signal });
    if (!csrf) throw new Error('Could not prepare a secure request. Please try again.');
    headers.set(csrf.headerName, csrf.token);
  }

  const response = await fetch(path, {
    ...requestOptions,
    credentials: 'same-origin',
    headers,
    body: json === undefined ? body : JSON.stringify(json),
  });

  if (!response.ok) {
    let problem: ApiProblem = {};
    try {
      const body: unknown = await response.json();
      if (body && typeof body === 'object') {
        problem = body as ApiProblem;
      }
    } catch {
      // Some failures may have an empty or non-JSON response body.
    }
    problem.requestId ||= response.headers.get('X-Request-ID') || undefined;
    throw new ApiError(response.status, problem);
  }

  if (response.status === 204 || response.status === 205 || response.headers.get('Content-Length') === '0') {
    return undefined;
  }

  return await response.json() as T;
}

export function describeApiError(error: unknown): string {
  if (error instanceof ApiError) {
    const fields = error.problem.fieldErrors?.map(field => `${field.field}: ${field.message}`).join('. ');
    const message = fields || error.message;
    return error.problem.requestId ? `${message} (Request ID: ${error.problem.requestId})` : message;
  }
  return 'Unable to complete the request. Please try again.';
}
