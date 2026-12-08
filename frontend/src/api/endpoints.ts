import type { ApiClient } from './client';
import type {
  Integrity,
  Lot,
  LotRequest,
  OperationRequest,
  OperationResponse,
  Page,
  Passport,
  Product,
  ProductRequest,
  PublicPassport,
  Recall,
  Timeline,
  TokenResponse,
} from './types';

/** Appels de l'application, tous adressés à l'api-gateway (routes du contrat OpenAPI). */
export function endpoints(api: ApiClient) {
  return {
    login: (username: string, password: string) => api.post<TokenResponse>('/auth/token', { username, password }),
    listProducts: () => api.get<Page<Product>>('/api/v1/products?page=0&size=100&sort=reference,asc'),
    createProduct: (request: ProductRequest) => api.post<Product>('/api/v1/products', request),
    listLots: () => api.get<Page<Lot>>('/api/v1/lots?page=0&size=100&sort=lotCode,desc'),
    createLot: (request: LotRequest) => api.post<Lot>('/api/v1/lots', request),
    getLot: (lotId: number) => api.get<Lot>(`/api/v1/lots/${lotId}`),
    recordOperation: (lotId: number, request: OperationRequest) =>
      api.post<OperationResponse>(`/api/v1/lots/${lotId}/operations`, request),
    getTimeline: (lotId: number) => api.get<Timeline>(`/api/v1/lots/${lotId}/timeline`),
    verifyIntegrity: (lotId: number) => api.get<Integrity>(`/api/v1/lots/${lotId}/integrity`),
    getPassport: (lotId: number) => api.get<Passport>(`/api/v1/lots/${lotId}/passport`),
    getQrCode: (lotId: number) => api.getBlob(`/api/v1/lots/${lotId}/passport/qr`),
    recallLot: (lotId: number, reason: string) => api.post<Recall>(`/api/v1/lots/${lotId}/recall`, { reason }),
    /** Route publique de la gateway (sans jeton), cible du QR code. */
    getPublicPassport: (lotCode: string) =>
      api.get<PublicPassport>(`/public/passport/${encodeURIComponent(lotCode)}`),
  };
}

export type Endpoints = ReturnType<typeof endpoints>;
