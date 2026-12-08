import type { CertificateStatus, ChainEventType, LotStatus } from '../api/types';

// Libellés français des valeurs du contrat.

export const EVENT_LABELS: Record<ChainEventType, string> = {
  WEAVING: 'Tissage',
  DYEING: 'Teinture',
  SEWING: 'Confection',
  QUALITY_CHECK: 'Contrôle qualité',
  SHIPPING: 'Expédition',
  RECALL: 'Rappel',
};

export const LOT_STATUS_LABELS: Record<LotStatus, string> = {
  IN_PRODUCTION: 'En production',
  SHIPPED: 'Expédié',
  RECALLED: 'Rappelé',
};

export const CERTIFICATE_LABELS: Record<CertificateStatus, string> = {
  NOT_PROVIDED: 'Sans certificat',
  VERIFIED: 'Certificat vérifié',
  CERTIFICATE_UNVERIFIED: 'Certificat non vérifié',
};

const DATE_FORMAT = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'medium', timeZone: 'UTC' });

/** Date ISO-8601 affichée en UTC (les horodatages de la chaîne sont en UTC). */
export function formatDate(iso: string): string {
  return `${DATE_FORMAT.format(new Date(iso))} UTC`;
}
