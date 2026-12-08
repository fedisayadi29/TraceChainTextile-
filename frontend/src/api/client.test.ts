import { describe, expect, it, vi } from 'vitest';
import { ApiError, createApiClient } from './client';

const BASE = 'http://gateway.test';

function jsonResponse(status: number, body: unknown, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
}

describe('client de la gateway', () => {
  it('appelle la gateway avec le jeton Bearer de la session', async () => {
    const fetchFn = vi.fn<typeof fetch>().mockResolvedValue(jsonResponse(200, { ok: true }));
    const api = createApiClient({ baseUrl: BASE, getToken: () => 'jeton-123', fetchFn });

    await api.get('/api/v1/lots/4');

    const [url, init] = fetchFn.mock.calls[0] ?? [];
    expect(url).toBe('http://gateway.test/api/v1/lots/4');
    expect(new Headers(init?.headers).get('Authorization')).toBe('Bearer jeton-123');
  });

  it("n'envoie pas d'en-tête Authorization sans session (route publique)", async () => {
    const fetchFn = vi.fn<typeof fetch>().mockResolvedValue(jsonResponse(200, {}));
    const api = createApiClient({ baseUrl: BASE, getToken: () => null, fetchFn });

    await api.get('/public/passport/LOT-2026-004');

    expect(new Headers(fetchFn.mock.calls[0]?.[1]?.headers).has('Authorization')).toBe(false);
  });

  it('abandonne une requête trop longue avec un message de délai dépassé', async () => {
    // fetch qui ne répond jamais, sauf annulation par le signal de délai
    const fetchFn = vi.fn<typeof fetch>((_input, init) => new Promise<Response>((_resolve, reject) => {
      init?.signal?.addEventListener('abort', () => reject(init.signal?.reason as Error));
    }));
    const api = createApiClient({ baseUrl: BASE, getToken: () => 'jeton', fetchFn, timeoutMs: 50 });

    const error = await api.get('/api/v1/lots').catch((failure: unknown) => failure);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(0);
    expect((error as ApiError).problem.title).toBe('Délai dépassé');
  });

  it('transforme une réponse ProblemDetail en ApiError lisible', async () => {
    const problem = {
      type: 'about:blank', title: 'Requête invalide', status: 400, detail: 'la requête contient 1 erreur(s) de validation',
      errors: [{ field: 'lotCode', message: 'le code de lot doit suivre le format LOT-AAAA-NNN' }],
    };
    const fetchFn = vi.fn<typeof fetch>().mockResolvedValue(jsonResponse(400, problem, 'application/problem+json'));
    const api = createApiClient({ baseUrl: BASE, getToken: () => 'jeton', fetchFn });

    const error = await api.post('/api/v1/lots', {}).catch((failure: unknown) => failure);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(400);
    expect((error as ApiError).problem.errors?.[0]?.field).toBe('lotCode');
    expect((error as ApiError).message).toBe('la requête contient 1 erreur(s) de validation');
  });

  it('reconstitue un ProblemDetail quand le corps n’est pas du JSON', async () => {
    const fetchFn = vi.fn<typeof fetch>().mockResolvedValue(new Response('Bad Gateway', { status: 502, statusText: 'Bad Gateway' }));
    const api = createApiClient({ baseUrl: BASE, getToken: () => null, fetchFn });

    await expect(api.get('/api/v1/lots')).rejects.toMatchObject({ status: 502, problem: { title: 'Bad Gateway' } });
  });

  it('signale une gateway injoignable avec le statut 0', async () => {
    const fetchFn = vi.fn<typeof fetch>().mockRejectedValue(new TypeError('Failed to fetch'));
    const api = createApiClient({ baseUrl: BASE, getToken: () => null, fetchFn });

    await expect(api.get('/api/v1/lots')).rejects.toMatchObject({ status: 0, problem: { title: 'Gateway injoignable' } });
  });

  it('déconnecte la session quand la gateway refuse le jeton (401)', async () => {
    const onUnauthorized = vi.fn();
    const fetchFn = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse(401, { title: 'Non authentifié', status: 401, detail: 'jeton expiré' }, 'application/problem+json'),
    );
    const api = createApiClient({ baseUrl: BASE, getToken: () => 'jeton-expire', fetchFn, onUnauthorized });

    await expect(api.get('/api/v1/lots')).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).toHaveBeenCalledOnce();
  });
});
