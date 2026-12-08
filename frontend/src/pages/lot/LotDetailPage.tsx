import { useCallback } from 'react';
import { formatDate } from '../../app/labels';
import { Link } from '../../app/router';
import { canWrite, useApp } from '../../app/session';
import { useResource } from '../../app/useResource';
import { LotStatusBadge } from '../../components/Badges';
import { Layout } from '../../components/Layout';
import { Loading, ProblemMessage } from '../../components/ProblemMessage';
import { OperationForm } from './OperationForm';
import { PassportSection } from './PassportSection';
import { RecallForm } from './RecallForm';
import { TimelineSection } from './TimelineSection';

/** Détail d'un lot : informations, opérations, timeline et intégrité, rappel, passeport. */
export function LotDetailPage({ lotId }: { lotId: number }) {
  const { api, session } = useApp();
  const loadLot = useCallback(() => api.getLot(lotId), [api, lotId]);
  const loadTimeline = useCallback(() => api.getTimeline(lotId), [api, lotId]);
  const lot = useResource(loadLot);
  const timeline = useResource(loadTimeline);
  const reloadLot = lot.reload;
  const reloadTimeline = timeline.reload;

  // Après une opération ou un rappel : statut du lot et timeline rechargés
  const refresh = useCallback(() => {
    reloadLot();
    reloadTimeline();
  }, [reloadLot, reloadTimeline]);

  return (
    <Layout>
      <p>
        <Link to="/lots">← Tous les lots</Link>
      </p>
      {lot.state.status === 'loading' && <Loading />}
      {lot.state.status === 'error' && <ProblemMessage error={lot.state.error} />}
      {lot.state.status === 'success' && (
        <>
          <div className="lot-header">
            <h1>{lot.state.data.lotCode}</h1>
            <LotStatusBadge status={lot.state.data.status} />
          </div>
          <p className="muted">
            {lot.state.data.quantity} pièces · origine {lot.state.data.originCountry} · créé le{' '}
            {formatDate(lot.state.data.createdAt)}
          </p>
          <div className="columns">
            <div>
              {canWrite(session) && lot.state.data.status !== 'RECALLED' && (
                <OperationForm lotId={lotId} onRecorded={refresh} />
              )}
              <TimelineSection lotId={lotId} timeline={timeline.state} />
            </div>
            <div>
              <PassportSection lotId={lotId} />
              {canWrite(session) && lot.state.data.status !== 'RECALLED' && (
                <RecallForm lotId={lotId} onRecalled={refresh} />
              )}
            </div>
          </div>
        </>
      )}
    </Layout>
  );
}
