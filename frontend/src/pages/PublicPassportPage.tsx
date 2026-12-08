import QRCode from 'qrcode';
import { useCallback, useEffect, useState } from 'react';
import { EVENT_LABELS, formatDate } from '../app/labels';
import { useApp } from '../app/session';
import { useResource } from '../app/useResource';
import { CertificateBadge, LotStatusBadge } from '../components/Badges';
import { Loading, ProblemMessage } from '../components/ProblemMessage';

/**
 * Page publique du passeport (cible du QR code) : accessible sans connexion, appelle la
 * route publique de la gateway. Affiche aussi le QR code de sa propre adresse, à partager.
 */
export function PublicPassportPage({ lotCode }: { lotCode: string }) {
  const { api } = useApp();
  const load = useCallback(() => api.getPublicPassport(lotCode), [api, lotCode]);
  const { state } = useResource(load);
  const qrSvg = useQrSvg(window.location.href);

  return (
    <div className="public">
      <header className="public__header">
        <span className="header__brand">
          TraceChain <span>Textile</span>
        </span>
        <span className="muted">Passeport numérique de produit</span>
      </header>
      <main className="main">
        {state.status === 'loading' && <Loading />}
        {state.status === 'error' && <ProblemMessage error={state.error} />}
        {state.status === 'success' && (
          <>
            {state.data.recalled && (
              <div className="notice notice--danger" role="alert">
                <strong>Ce lot a fait l'objet d'un rappel.</strong> {state.data.recallReason}
              </div>
            )}
            <section className="card passport">
              {qrSvg && <img className="passport__qr" src={qrSvg} alt={`QR code de la page du lot ${state.data.lotCode}`} />}
              <div>
                <h1>{state.data.productName}</h1>
                <p>
                  Lot <code>{state.data.lotCode}</code> <LotStatusBadge status={state.data.status} />
                </p>
                <p>Composition : {state.data.composition}</p>
                <p>Pays de fabrication : {state.data.originCountry}</p>
              </div>
            </section>
            <section className="card">
              <h2>Étapes de fabrication</h2>
              {state.data.steps.length === 0 && <p className="muted">Aucune étape publiée pour ce lot.</p>}
              <ol className="timeline">
                {state.data.steps.map((step) => (
                  <li key={`${step.type}-${step.timestamp}`} className="timeline__item">
                    <div className="timeline__head">
                      <strong>{EVENT_LABELS[step.type]}</strong>
                      {step.certificateStatus && <CertificateBadge status={step.certificateStatus} />}
                      <span className="muted">{formatDate(step.timestamp)}</span>
                    </div>
                    {step.site && <div>{step.site}</div>}
                  </li>
                ))}
              </ol>
            </section>
          </>
        )}
      </main>
    </div>
  );
}

/** QR code SVG (sans canvas) encodant l'adresse donnée, sous forme d'URL data:. */
function useQrSvg(text: string): string | null {
  const [svg, setSvg] = useState<string | null>(null);
  useEffect(() => {
    let active = true;
    QRCode.toString(text, { type: 'svg', errorCorrectionLevel: 'M', margin: 1 }).then(
      (markup) => {
        if (active) {
          setSvg(`data:image/svg+xml;charset=utf-8,${encodeURIComponent(markup)}`);
        }
      },
      () => {
        if (active) {
          setSvg(null);
        }
      },
    );
    return () => {
      active = false;
    };
  }, [text]);
  return svg;
}
