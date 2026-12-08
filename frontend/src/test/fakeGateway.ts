import type { CertificateStatus, ChainEventType, Lot, OperationRequest, Product, Role, TimelineEvent } from '../api/types';

/** Appel reçu par la gateway simulée (pour vérifier ce que le frontend envoie). */
export interface RecordedCall {
  method: string;
  path: string;
  authorization: string | null;
  body: unknown;
}

interface FakeOptions {
  /** Le compliance-service est-il joignable ? Sinon, repli CERTIFICATE_UNVERIFIED. */
  complianceUp?: boolean;
}

/** Identifiants de test générés à l'exécution : aucun mot de passe n'est écrit dans le code. */
export const TEST_CREDENTIALS = {
  manufacturer: { username: 'fabricant', password: crypto.randomUUID() },
  auditor: { username: 'auditeur', password: crypto.randomUUID() },
};

const USERS: Record<string, { password: string; role: Role }> = {
  [TEST_CREDENTIALS.manufacturer.username]: { password: TEST_CREDENTIALS.manufacturer.password, role: 'MANUFACTURER' },
  [TEST_CREDENTIALS.auditor.username]: { password: TEST_CREDENTIALS.auditor.password, role: 'AUDITOR' },
};

function json(status: number, body: unknown, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
}

function problem(status: number, title: string, detail: string, extra: Record<string, unknown> = {}): Response {
  return json(status, { type: 'about:blank', title, status, detail, ...extra }, 'application/problem+json');
}

/**
 * Gateway simulée en mémoire, au plus près du vrai contrat : jetons, rôles (403 pour un
 * auditeur qui écrit), ProblemDetail, chaîne de traçabilité, repli du certificat, falsification.
 */
export function createFakeGateway(options: FakeOptions = {}) {
  const calls: RecordedCall[] = [];
  const tokens = new Map<string, Role>();
  const products: Product[] = [
    { id: 1, reference: 'TSH-COT-001', name: 'T-shirt coton biologique', composition: '100% coton biologique', createdAt: '2026-11-02T08:00:00Z' },
  ];
  const lots: Lot[] = [
    { id: 4, lotCode: 'LOT-2026-004', productId: 1, quantity: 300, originCountry: 'TN', status: 'IN_PRODUCTION', createdAt: '2026-11-15T09:00:00Z' },
  ];
  const chains = new Map<number, TimelineEvent[]>();
  const recallReasons = new Map<number, string>();
  const state = { complianceUp: options.complianceUp ?? true, tamperedIndex: null as number | null };

  function append(lotId: number, type: ChainEventType, payload: Record<string, unknown>): TimelineEvent {
    const chain = chains.get(lotId) ?? [];
    const event: TimelineEvent = {
      eventId: `evt-${lotId}-${chain.length}`,
      type,
      payload,
      timestamp: new Date(Date.UTC(2026, 11, 1, 9, chain.length)).toISOString(),
      sequence: chain.length,
      previousHash: chain.length === 0 ? 'GENESIS' : (chain[chain.length - 1]?.hash ?? ''),
      hash: (chain.length + 1).toString(16).padStart(64, 'a'),
    };
    chains.set(lotId, [...chain, event]);
    return event;
  }

  function handle(method: string, path: string, role: Role | null, body: unknown): Response {
    if (method === 'POST' && path === '/auth/token') {
      const { username, password } = body as { username: string; password: string };
      const user = USERS[username];
      if (!user || user.password !== password) {
        return problem(401, 'Non authentifié', 'identifiant ou mot de passe incorrect');
      }
      const token = `jeton-${username}`;
      tokens.set(token, user.role);
      return json(200, { accessToken: token, tokenType: 'Bearer', expiresIn: 3600, roles: [user.role] });
    }
    const publicMatch = /^\/public\/passport\/(.+)$/.exec(path);
    if (method === 'GET' && publicMatch?.[1]) {
      const lot = lots.find((candidate) => candidate.lotCode === decodeURIComponent(publicMatch[1] ?? ''));
      if (!lot) {
        return problem(404, 'Ressource introuvable', 'lot introuvable');
      }
      const product = products.find((candidate) => candidate.id === lot.productId);
      return json(200, {
        lotCode: lot.lotCode,
        productName: product?.name,
        composition: product?.composition,
        originCountry: lot.originCountry,
        status: lot.status,
        recalled: lot.status === 'RECALLED',
        recallReason: recallReasons.get(lot.id) ?? null,
        steps: (chains.get(lot.id) ?? []).map((event) => ({
          type: event.type,
          site: (event.payload.site as string | undefined) ?? null,
          certificateStatus: (event.payload.certificateStatus as CertificateStatus | undefined) ?? null,
          timestamp: event.timestamp,
        })),
      });
    }
    if (role === null) {
      return problem(401, 'Non authentifié', 'authentification requise : fournissez un jeton Bearer obtenu sur /auth/token');
    }
    if (method !== 'GET' && role !== 'MANUFACTURER') {
      return problem(403, 'Accès refusé', `rôle insuffisant pour ${method} ${path} (écriture réservée à MANUFACTURER)`);
    }
    const page = <T,>(content: T[]) => json(200, { content, page: { size: 100, number: 0, totalElements: content.length, totalPages: 1 } });
    if (path.startsWith('/api/v1/products')) {
      if (method === 'POST') {
        const request = body as Omit<Product, 'id' | 'createdAt'>;
        const created = { ...request, id: products.length + 1, createdAt: new Date().toISOString() };
        products.push(created);
        return json(201, created);
      }
      return page(products);
    }
    if (method === 'POST' && path === '/api/v1/lots') {
      const request = body as Omit<Lot, 'id' | 'status' | 'createdAt'>;
      if (lots.some((lot) => lot.lotCode === request.lotCode)) {
        return problem(409, 'Conflit', `le code de lot ${request.lotCode} existe déjà`);
      }
      const created: Lot = { ...request, id: 10 + lots.length, status: 'IN_PRODUCTION', createdAt: new Date().toISOString() };
      lots.push(created);
      return json(201, created);
    }
    if (path.startsWith('/api/v1/lots?')) {
      return page(lots);
    }
    const lotMatch = /^\/api\/v1\/lots\/(\d+)(\/.*)?$/.exec(path);
    const lot = lots.find((candidate) => candidate.id === Number(lotMatch?.[1]));
    if (!lotMatch || !lot) {
      return problem(404, 'Ressource introuvable', `ressource ${path} introuvable`);
    }
    switch (`${method} ${lotMatch[2] ?? ''}`) {
      case 'GET ':
        return json(200, lot);
      case 'POST /operations': {
        const request = body as OperationRequest;
        const certificateStatus: CertificateStatus = !request.certificateId
          ? 'NOT_PROVIDED'
          : state.complianceUp
            ? 'VERIFIED'
            : 'CERTIFICATE_UNVERIFIED';
        const event = append(lot.id, request.type, { site: request.site, certificateStatus });
        return json(201, {
          eventId: event.eventId, lotId: lot.id, type: request.type, site: request.site,
          certificateId: request.certificateId ?? null, certificateStatus,
          timestamp: event.timestamp, sequence: event.sequence, hash: event.hash,
        });
      }
      case 'GET /timeline':
        return json(200, { lotId: lot.id, lotCode: lot.lotCode, events: chains.get(lot.id) ?? [] });
      case 'GET /integrity': {
        const checked = chains.get(lot.id)?.length ?? 0;
        const corrupted = state.tamperedIndex !== null && state.tamperedIndex < checked;
        return json(200, {
          lotId: lot.id, valid: !corrupted, checkedEvents: corrupted ? (state.tamperedIndex ?? 0) + 1 : checked,
          firstCorruptedIndex: corrupted ? state.tamperedIndex : null,
          reason: corrupted ? 'hachage recalculé différent du hachage stocké : contenu du maillon altéré' : null,
          verifiedAt: new Date().toISOString(),
        });
      }
      case 'GET /passport':
        return json(200, {
          lotId: lot.id, lotCode: lot.lotCode, product: products.find((p) => p.id === lot.productId),
          quantity: lot.quantity, originCountry: lot.originCountry, status: lot.status,
          qrPayload: `http://localhost:3000/p/${lot.lotCode}`, generatedAt: new Date().toISOString(),
        });
      case 'GET /passport/qr':
        return new Response(new Blob([new Uint8Array([0x89, 0x50, 0x4e, 0x47])], { type: 'image/png' }), {
          status: 200, headers: { 'Content-Type': 'image/png' },
        });
      case 'POST /recall': {
        if (lot.status === 'RECALLED') {
          return problem(409, 'Conflit', `le lot ${lot.lotCode} est déjà rappelé`);
        }
        const { reason } = body as { reason: string };
        append(lot.id, 'RECALL', { reason });
        lot.status = 'RECALLED';
        recallReasons.set(lot.id, reason);
        return json(201, { id: 1, lotId: lot.id, reason, createdAt: new Date().toISOString() });
      }
      default:
        return problem(404, 'Ressource introuvable', `ressource ${path} introuvable`);
    }
  }

  const fetchFn: typeof fetch = (input, init) => {
    const url = new URL(typeof input === 'string' ? input : input instanceof URL ? input.href : input.url);
    const headers = new Headers(init?.headers);
    const authorization = headers.get('Authorization');
    const method = init?.method ?? 'GET';
    const path = `${url.pathname}${url.search}`;
    const body: unknown = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    calls.push({ method, path, authorization, body });
    const role = authorization?.startsWith('Bearer ') ? (tokens.get(authorization.slice(7)) ?? null) : null;
    return Promise.resolve(handle(method, path, role, body));
  };

  return {
    fetchFn,
    calls,
    /** Simule l'arrêt du compliance-service (repli côté passport-service). */
    stopCompliance: () => {
      state.complianceUp = false;
    },
    /** Simule scripts/tamper.sql : le maillon d'indice donné est falsifié. */
    tamper: (index: number) => {
      state.tamperedIndex = index;
    },
  };
}
