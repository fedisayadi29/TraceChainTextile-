import { useCallback, useEffect, useMemo } from 'react';
import type { Passport } from '../../api/types';
import { Link } from '../../app/router';
import { useApp } from '../../app/session';
import { useResource } from '../../app/useResource';
import { Loading, ProblemMessage } from '../../components/ProblemMessage';

/**
 * Passeport du lot et QR code PNG généré par le passport-service (ZXing). Le QR code n'est
 * demandé qu'une fois le passeport obtenu : le passeport est créé à la première consultation,
 * et deux premières consultations simultanées entreraient en conflit côté serveur.
 */
export function PassportSection({ lotId }: { lotId: number }) {
  const { api } = useApp();
  const loadPassport = useCallback(() => api.getPassport(lotId), [api, lotId]);
  const passport = useResource(loadPassport);

  return (
    <section className="card" aria-label="Passeport">
      <h2>Passeport numérique</h2>
      {passport.state.status === 'loading' && <Loading />}
      {passport.state.status === 'error' && <ProblemMessage error={passport.state.error} />}
      {passport.state.status === 'success' && <PassportDetails lotId={lotId} passport={passport.state.data} />}
    </section>
  );
}

function PassportDetails({ lotId, passport }: { lotId: number; passport: Passport }) {
  const { api } = useApp();
  const loadQr = useCallback(() => api.getQrCode(lotId), [api, lotId]);
  const qr = useResource(loadQr);
  const qrUrl = useObjectUrl(qr.state.status === 'success' ? qr.state.data : null);

  return (
    <div className="passport">
      {qrUrl && <img className="passport__qr" src={qrUrl} alt={`QR code du passeport ${passport.lotCode}`} />}
      <div>
        <p>
          URL publique : <code>{passport.qrPayload}</code>
        </p>
        <Link to={`/p/${encodeURIComponent(passport.lotCode)}`} className="button button--secondary">
          Voir la page publique
        </Link>
        {qr.state.status === 'error' && <ProblemMessage error={qr.state.error} />}
      </div>
    </div>
  );
}

/** URL objet d'un blob, libérée quand le blob change ou que le composant disparaît. */
function useObjectUrl(blob: Blob | null): string | null {
  const url = useMemo(() => (blob ? URL.createObjectURL(blob) : null), [blob]);
  useEffect(
    () => () => {
      if (url) {
        URL.revokeObjectURL(url);
      }
    },
    [url],
  );
  return url;
}
