// Types alignés sur contracts/openapi/passport-v1.yaml et sur /auth/token de la gateway.

export type Role = 'MANUFACTURER' | 'AUDITOR';
export type LotStatus = 'IN_PRODUCTION' | 'SHIPPED' | 'RECALLED';
export type OperationType = 'WEAVING' | 'DYEING' | 'SEWING' | 'QUALITY_CHECK' | 'SHIPPING';
export type ChainEventType = OperationType | 'RECALL';
export type CertificateStatus = 'NOT_PROVIDED' | 'VERIFIED' | 'CERTIFICATE_UNVERIFIED';

/** Erreur RFC 9457 renvoyée par la gateway ou le passport-service. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status: number;
  detail?: string;
  instance?: string;
  errors?: { field: string; message: string }[];
  grpcStatus?: string;
  reason?: string;
  certificateId?: string;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  roles: Role[];
}

export interface PageMetadata {
  size: number;
  number: number;
  totalElements: number;
  totalPages: number;
}

export interface Page<T> {
  content: T[];
  page: PageMetadata;
}

export interface Product {
  id: number;
  reference: string;
  name: string;
  composition: string;
  createdAt: string;
}

export interface ProductRequest {
  reference: string;
  name: string;
  composition: string;
}

export interface Lot {
  id: number;
  lotCode: string;
  productId: number;
  quantity: number;
  originCountry: string;
  status: LotStatus;
  createdAt: string;
}

export interface LotRequest {
  lotCode: string;
  productId: number;
  quantity: number;
  originCountry: string;
}

export interface OperationRequest {
  type: OperationType;
  site: string;
  certificateId?: string;
  notes?: string;
}

export interface OperationResponse {
  eventId: string;
  lotId: number;
  type: OperationType;
  site: string;
  certificateId: string | null;
  certificateStatus: CertificateStatus;
  timestamp: string;
  sequence: number;
  hash: string;
}

export interface TimelineEvent {
  eventId: string;
  type: ChainEventType;
  payload: Record<string, unknown>;
  timestamp: string;
  sequence: number;
  previousHash: string;
  hash: string;
}

export interface Timeline {
  lotId: number;
  lotCode: string;
  events: TimelineEvent[];
}

export interface Integrity {
  lotId: number;
  valid: boolean;
  checkedEvents: number;
  firstCorruptedIndex: number | null;
  reason: string | null;
  verifiedAt: string;
}

export interface Passport {
  lotId: number;
  lotCode: string;
  product: Product;
  quantity: number;
  originCountry: string;
  status: LotStatus;
  qrPayload: string;
  generatedAt: string;
}

export interface Recall {
  id: number;
  lotId: number;
  reason: string;
  createdAt: string;
}

export interface PublicPassport {
  lotCode: string;
  productName: string;
  composition: string;
  originCountry: string;
  status: LotStatus;
  recalled: boolean;
  recallReason: string | null;
  steps: {
    type: ChainEventType;
    site: string | null;
    certificateStatus: CertificateStatus | null;
    timestamp: string;
  }[];
}
