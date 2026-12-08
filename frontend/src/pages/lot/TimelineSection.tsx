import { useState } from 'react';
import { toApiError, type ApiError } from '../../api/client';
import type { CertificateStatus, Integrity, Timeline } from '../../api/types';
import { EVENT_LABELS, formatDate } from '../../app/labels';
import { useApp } from '../../app/session';
import type { ResourceState } from '../../app/useResource';
import { CertificateBadge, IntegrityBadge } from '../../components/Badges';
import { Loading, ProblemMessage } from '../../components/ProblemMessage';

function isCertificateStatus(value: unknown): value is CertificateStatus {
  return value === 'NOT_PROVIDED' || value === 'VERIFIED' || value === 'CERTIFICATE_UNVERIFIED';
}

/**
 * Timeline du lot (gRPC GetHistory agrégé par le passport-service) et vérification de la
 * chaîne (VerifyChain) : badge vert si intègre, rouge avec le maillon corrompu sinon.
 */
export function TimelineSection({ lotId, timeline }: { lotId: number; timeline: ResourceState<Timeline> }) {
  const { api } = useApp();
  const [integrity, setIntegrity] = useState<Integrity | null>(null);
  const [checking, setChecking] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function verify() {
    setChecking(true);
    setError(null);
    try {
      setIntegrity(await api.verifyIntegrity(lotId));
    } catch (failure) {
      setError(toApiError(failure));
    } finally {
      setChecking(false);
    }
  }

  const corruptedIndex = integrity && !integrity.valid ? integrity.firstCorruptedIndex : null;

  return (
    <section className="card" aria-label="Timeline">
      <div className="section-header">
        <h2>Timeline de traçabilité</h2>
        <button type="button" className="button button--secondary" onClick={() => void verify()} disabled={checking}>
          {checking ? 'Vérification…' : "Vérifier l'intégrité"}
        </button>
      </div>
      {integrity && <IntegrityBadge integrity={integrity} />}
      {error && <ProblemMessage error={error} />}
      {timeline.status === 'loading' && <Loading />}
      {timeline.status === 'error' && <ProblemMessage error={timeline.error} />}
      {timeline.status === 'success' && timeline.data.events.length === 0 && (
        <p className="muted">Aucune opération enregistrée pour ce lot.</p>
      )}
      {timeline.status === 'success' && timeline.data.events.length > 0 && (
        <ol className="timeline">
          {timeline.data.events.map((event) => {
            const certificate = event.payload.certificateStatus;
            const site = event.payload.site;
            return (
              <li
                key={event.eventId}
                className={event.sequence === corruptedIndex ? 'timeline__item timeline__item--corrupted' : 'timeline__item'}
              >
                <div className="timeline__head">
                  <span className="timeline__seq">#{event.sequence}</span>
                  <strong>{EVENT_LABELS[event.type]}</strong>
                  {isCertificateStatus(certificate) && <CertificateBadge status={certificate} />}
                  <span className="muted">{formatDate(event.timestamp)}</span>
                </div>
                {typeof site === 'string' && <div>{site}</div>}
                {typeof event.payload.reason === 'string' && <div>Motif : {event.payload.reason}</div>}
                <div className="timeline__hash" title={`précédent : ${event.previousHash}`}>
                  hash <code>{event.hash.slice(0, 16)}…</code>
                </div>
              </li>
            );
          })}
        </ol>
      )}
    </section>
  );
}
