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

interface ApiRequestOptions extends Omit<RequestInit, 'body'> {
  json?: unknown;
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T | undefined> {
  const { json, headers: suppliedHeaders, ...requestOptions } = options;
  const headers = new Headers(suppliedHeaders);
  headers.set('Accept', 'application/json, application/problem+json');

  if (json !== undefined) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(path, {
    ...requestOptions,
    credentials: 'same-origin',
    headers,
    body: json === undefined ? undefined : JSON.stringify(json),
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
