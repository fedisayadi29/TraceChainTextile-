import { useState, type FormEvent } from 'react';
import { toApiError, type ApiError } from '../../api/client';
import { useApp } from '../../app/session';
import { ProblemMessage } from '../../components/ProblemMessage';

/** Rappel du lot : événement RECALL dans la chaîne, puis lot au statut RECALLED. */
export function RecallForm({ lotId, onRecalled }: { lotId: number; onRecalled: () => void }) {
  const { api } = useApp();
  const [reason, setReason] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!window.confirm('Confirmer le rappel du lot ? Cette action est définitive.')) {
      return;
    }
    setPending(true);
    setError(null);
    try {
      await api.recallLot(lotId, reason);
      onRecalled();
    } catch (failure) {
      setError(toApiError(failure));
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="card card--danger form-grid" onSubmit={(event) => void onSubmit(event)} aria-label="Rappel du lot">
      <h2>Rappel du lot</h2>
      <label>
        Motif
        <textarea value={reason} onChange={(event) => setReason(event.target.value)} minLength={5} maxLength={500} required />
      </label>
      {error && <ProblemMessage error={error} />}
      <button type="submit" className="button button--danger" disabled={pending}>
        {pending ? 'Rappel…' : 'Rappeler le lot'}
      </button>
    </form>
  );
}
