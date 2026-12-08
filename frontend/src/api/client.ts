import type { ProblemDetail } from './types';

/** Erreur d'appel : statut HTTP (0 si la gateway est injoignable) et ProblemDetail reçu ou reconstitué. */
export class ApiError extends Error {
  readonly status: number;
  readonly problem: ProblemDetail;

  constructor(problem: ProblemDetail) {
    super(problem.detail ?? problem.title ?? `Erreur HTTP ${problem.status}`);
    this.name = 'ApiError';
    this.status = problem.status;
    this.problem = problem;
  }
}

export interface ApiClientOptions {
  baseUrl: string;
  /** Jeton courant (gardé en mémoire de l'application), ou null si non connecté. */
  getToken: () => string | null;
  /** Appelé quand la gateway répond 401 alors qu'un jeton était présenté (jeton expiré). */
  onUnauthorized?: () => void;
  fetchFn?: typeof fetch;
  /**
   * Délai maximal d'une requête. 20 s par défaut : un peu plus que le response-timeout de la
   * gateway (15 s), pour que l'utilisateur voie d'abord l'erreur propre de la gateway.
   */
  timeoutMs?: number;
}

const DEFAULT_TIMEOUT_MS = 20_000;

export interface ApiClient {
  get<T>(path: string): Promise<T>;
  post<T>(path: string, body: unknown): Promise<T>;
  getBlob(path: string): Promise<Blob>;
}

/** Client HTTP de la gateway : ajoute le jeton Bearer et transforme toute erreur en ApiError. */
export function createApiClient(options: ApiClientOptions): ApiClient {
  const fetchFn = options.fetchFn ?? ((input: RequestInfo | URL, init?: RequestInit) => fetch(input, init));

  async function send(path: string, init: RequestInit): Promise<Response> {
    const headers = new Headers(init.headers);
    const token = options.getToken();
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
    }
    const timeoutMs = options.timeoutMs ?? DEFAULT_TIMEOUT_MS;
    let response: Response;
    try {
      response = await fetchFn(`${options.baseUrl}${path}`, { ...init, headers, signal: AbortSignal.timeout(timeoutMs) });
    } catch (error) {
      // Reconnu par son nom : la classe DOMException diffère selon l'environnement (navigateur, jsdom)
      if (typeof error === 'object' && error !== null && (error as { name?: unknown }).name === 'TimeoutError') {
        throw new ApiError({
          status: 0,
          title: 'Délai dépassé',
          detail: `La gateway n'a pas répondu en ${timeoutMs / 1000} s. Réessayez dans un instant.`,
        });
      }
      throw new ApiError({
        status: 0,
        title: 'Gateway injoignable',
        detail: `Impossible de joindre ${options.baseUrl}. Vérifiez que l'api-gateway est démarrée.`,
      });
    }
    if (!response.ok) {
      if (response.status === 401 && token) {
        options.onUnauthorized?.();
      }
      throw new ApiError(await readProblem(response));
    }
    return response;
  }

  return {
    async get<T>(path: string): Promise<T> {
      const response = await send(path, { method: 'GET', headers: { Accept: 'application/json' } });
      return (await response.json()) as T;
    },
    async post<T>(path: string, body: unknown): Promise<T> {
      const response = await send(path, {
        method: 'POST',
        headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      return (await response.json()) as T;
    },
    async getBlob(path: string): Promise<Blob> {
      const response = await send(path, { method: 'GET' });
      return response.blob();
    },
  };
}

/** Lit le ProblemDetail de la réponse ; si le corps n'est pas du JSON, en reconstitue un. */
async function readProblem(response: Response): Promise<ProblemDetail> {
  const contentType = response.headers.get('Content-Type') ?? '';
  if (contentType.includes('json')) {
    try {
      const body = (await response.json()) as Partial<ProblemDetail>;
      return { ...body, status: body.status ?? response.status };
    } catch {
      // Corps JSON illisible : on retombe sur le statut HTTP seul
    }
  }
  return { status: response.status, title: response.statusText || `Erreur HTTP ${response.status}` };
}

/** Normalise n'importe quelle erreur levée en ApiError affichable. */
export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }
  return new ApiError({ status: 0, title: 'Erreur inattendue', detail: error instanceof Error ? error.message : String(error) });
}
