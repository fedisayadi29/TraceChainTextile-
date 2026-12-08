import { useState, type FormEvent } from 'react';
import { toApiError, type ApiError } from '../api/client';
import { navigate } from '../app/router';
import { useApp } from '../app/session';
import { ProblemMessage } from '../components/ProblemMessage';

/** Connexion : POST /auth/token sur la gateway ; le jeton reste en mémoire de l'application. */
export function LoginPage() {
  const { api, signIn } = useApp();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    try {
      const token = await api.login(username, password);
      signIn(username, token);
      navigate('/lots');
    } catch (failure) {
      setError(toApiError(failure));
      setPending(false);
    }
  }

  return (
    <div className="login">
      <form className="card login__card" onSubmit={(event) => void onSubmit(event)}>
        <h1>
          TraceChain <span className="accent">Textile</span>
        </h1>
        <p className="muted">Passeport numérique de produit : connexion fabricant ou auditeur.</p>
        <label>
          Identifiant
          <input value={username} onChange={(event) => setUsername(event.target.value)} autoComplete="username" required />
        </label>
        <label>
          Mot de passe
          <input
            type="password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            autoComplete="current-password"
            required
          />
        </label>
        {error && <ProblemMessage error={error} />}
        <button type="submit" className="button" disabled={pending}>
          {pending ? 'Connexion…' : 'Se connecter'}
        </button>
      </form>
    </div>
  );
}
