import type { CertificateStatus, Integrity, LotStatus } from '../api/types';
import { CERTIFICATE_LABELS, LOT_STATUS_LABELS } from '../app/labels';

export function LotStatusBadge({ status }: { status: LotStatus }) {
  const tone = status === 'RECALLED' ? 'danger' : status === 'SHIPPED' ? 'info' : 'neutral';
  return <span className={`badge badge--${tone}`}>{LOT_STATUS_LABELS[status]}</span>;
}

/** Statut du certificat ; CERTIFICATE_UNVERIFIED (repli du circuit breaker) est mis en évidence. */
export function CertificateBadge({ status }: { status: CertificateStatus }) {
  const tone = status === 'VERIFIED' ? 'success' : status === 'CERTIFICATE_UNVERIFIED' ? 'warning' : 'neutral';
  return (
    <span className={`badge badge--${tone}`} title={status}>
      {CERTIFICATE_LABELS[status]}
    </span>
  );
}

/** Résultat de VerifyChain : vert si la chaîne est intègre, rouge avec le maillon corrompu sinon. */
export function IntegrityBadge({ integrity }: { integrity: Integrity }) {
  if (integrity.valid) {
    return (
      <span className="badge badge--success badge--large" role="status">
        Chaîne intègre · {integrity.checkedEvents} maillon(s) vérifié(s)
      </span>
    );
  }
  return (
    <span className="badge badge--danger badge--large" role="status">
      Chaîne corrompue · maillon {integrity.firstCorruptedIndex ?? '?'}
      {integrity.reason && <span className="badge__detail"> ({integrity.reason})</span>}
    </span>
  );
}
