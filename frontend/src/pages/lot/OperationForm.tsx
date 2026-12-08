import { useState, type FormEvent } from 'react';
import { toApiError, type ApiError } from '../../api/client';
import type { OperationResponse, OperationType } from '../../api/types';
import { EVENT_LABELS } from '../../app/labels';
import { useApp } from '../../app/session';
import { CertificateBadge } from '../../components/Badges';
import { ProblemMessage } from '../../components/ProblemMessage';

const OPERATION_TYPES: OperationType[] = ['WEAVING', 'DYEING', 'SEWING', 'QUALITY_CHECK', 'SHIPPING'];

/**
 * Déclaration d'une opération. Avec certificat, le passport-service le vérifie en SOAP ; si le
 * compliance-service est indisponible, l'opération est enregistrée en CERTIFICATE_UNVERIFIED.
 */
export function OperationForm({ lotId, onRecorded }: { lotId: number; onRecorded: () => void }) {
  const { api } = useApp();
  const [type, setType] = useState<OperationType>('WEAVING');
  const [site, setSite] = useState('');
  const [certificateId, setCertificateId] = useState('');
  const [notes, setNotes] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);
  const [recorded, setRecorded] = useState<OperationResponse | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    setRecorded(null);
    try {
      const result = await api.recordOperation(lotId, {
        type,
        site,
        ...(certificateId.trim() ? { certificateId: certificateId.trim() } : {}),
        ...(notes.trim() ? { notes: notes.trim() } : {}),
      });
      setRecorded(result);
      setCertificateId('');
      setNotes('');
      onRecorded();
    } catch (failure) {
      setError(toApiError(failure));
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="card form-grid" onSubmit={(event) => void onSubmit(event)} aria-label="Nouvelle opération">
      <h2>Nouvelle opération</h2>
      <label>
        Type
        <select value={type} onChange={(event) => setType(event.target.value as OperationType)}>
          {OPERATION_TYPES.map((value) => (
            <option key={value} value={value}>
              {EVENT_LABELS[value]}
            </option>
          ))}
        </select>
      </label>
      <label>
        Site
        <input value={site} onChange={(event) => setSite(event.target.value)} placeholder="Atelier de tissage - Monastir" required />
      </label>
      <label>
        Certificat (facultatif)
        <input value={certificateId} onChange={(event) => setCertificateId(event.target.value.toUpperCase())} placeholder="GOTS-2026-0001" />
      </label>
      <label>
        Notes (facultatif)
        <input value={notes} onChange={(event) => setNotes(event.target.value)} maxLength={500} />
      </label>
      {error && <ProblemMessage error={error} />}
      {recorded && (
        <div className={recorded.certificateStatus === 'CERTIFICATE_UNVERIFIED' ? 'notice notice--warning' : 'notice'} role="status">
          Opération n°{recorded.sequence} enregistrée dans la chaîne. <CertificateBadge status={recorded.certificateStatus} />
          {recorded.certificateStatus === 'CERTIFICATE_UNVERIFIED' && (
            <p>
              L'organisme de certification était injoignable : l'opération est enregistrée, mais le certificat{' '}
              <code>{recorded.certificateId}</code> n'a pas pu être vérifié (repli du circuit breaker).
            </p>
          )}
        </div>
      )}
      <button type="submit" className="button" disabled={pending}>
        {pending ? 'Enregistrement…' : "Enregistrer l'opération"}
      </button>
    </form>
  );
}
