import { useCallback, useState, type FormEvent } from 'react';
import { toApiError, type ApiError } from '../api/client';
import { canWrite, useApp } from '../app/session';
import { useResource } from '../app/useResource';
import { Layout } from '../components/Layout';
import { Loading, ProblemMessage } from '../components/ProblemMessage';

/** Référentiel des produits : liste et création (MANUFACTURER). */
export function ProductsPage() {
  const { api, session } = useApp();
  const load = useCallback(() => api.listProducts(), [api]);
  const { state, reload } = useResource(load);

  return (
    <Layout>
      <h1>Produits</h1>
      {canWrite(session) && <ProductForm onCreated={reload} />}
      <section className="card">
        <h2>Référentiel</h2>
        {state.status === 'loading' && <Loading />}
        {state.status === 'error' && <ProblemMessage error={state.error} />}
        {state.status === 'success' && (
          <table className="table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Nom</th>
                <th>Composition</th>
              </tr>
            </thead>
            <tbody>
              {state.data.content.map((product) => (
                <tr key={product.id}>
                  <td>
                    <code>{product.reference}</code>
                  </td>
                  <td>{product.name}</td>
                  <td>{product.composition}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </Layout>
  );
}

function ProductForm({ onCreated }: { onCreated: () => void }) {
  const { api } = useApp();
  const [reference, setReference] = useState('');
  const [name, setName] = useState('');
  const [composition, setComposition] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    try {
      await api.createProduct({ reference, name, composition });
      setReference('');
      setName('');
      setComposition('');
      onCreated();
    } catch (failure) {
      setError(toApiError(failure));
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="card form-grid" onSubmit={(event) => void onSubmit(event)}>
      <h2>Nouveau produit</h2>
      <label>
        Référence
        <input value={reference} onChange={(event) => setReference(event.target.value.toUpperCase())} placeholder="TSH-COT-010" required />
      </label>
      <label>
        Nom
        <input value={name} onChange={(event) => setName(event.target.value)} required />
      </label>
      <label>
        Composition
        <input value={composition} onChange={(event) => setComposition(event.target.value)} placeholder="100% coton biologique" required />
      </label>
      {error && <ProblemMessage error={error} />}
      <button type="submit" className="button" disabled={pending}>
        {pending ? 'Création…' : 'Créer le produit'}
      </button>
    </form>
  );
}
