import type { ApiError } from '../api/client';

/** Affiche un ProblemDetail : titre, détail, erreurs de validation et indications techniques. */
export function ProblemMessage({ error }: { error: ApiError }) {
  const { problem } = error;
  return (
    <div className="problem" role="alert">
      <strong>
        {problem.title ?? 'Erreur'}
        {problem.status > 0 && <span className="problem__status"> ({problem.status})</span>}
      </strong>
      {problem.detail && <p>{problem.detail}</p>}
      {problem.errors && problem.errors.length > 0 && (
        <ul>
          {problem.errors.map((fieldError) => (
            <li key={`${fieldError.field}-${fieldError.message}`}>
              <code>{fieldError.field}</code> : {fieldError.message}
            </li>
          ))}
        </ul>
      )}
      {(problem.reason ?? problem.grpcStatus) && (
        <p className="problem__meta">Code : {problem.reason ?? problem.grpcStatus}</p>
      )}
    </div>
  );
}

/** Indicateur de chargement accessible. */
export function Loading({ label = 'Chargement…' }: { label?: string }) {
  return (
    <p className="loading" role="status">
      {label}
    </p>
  );
}
