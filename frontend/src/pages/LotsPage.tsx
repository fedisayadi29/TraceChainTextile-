import { useCallback, useState, type FormEvent } from 'react';
import { toApiError, type ApiError } from '../api/client';
import type { Product } from '../api/types';
import { Link } from '../app/router';
import { canWrite, useApp } from '../app/session';
import { useResource } from '../app/useResource';
import { LotStatusBadge } from '../components/Badges';
import { Layout } from '../components/Layout';
import { Loading, ProblemMessage } from '../components/ProblemMessage';

/** Lots de production : liste et création (MANUFACTURER). */
export function LotsPage() {
  const { api, session } = useApp();
  const loadLots = useCallback(() => api.listLots(), [api]);
  const loadProducts = useCallback(() => api.listProducts(), [api]);
  const lots = useResource(loadLots);
  const products = useResource(loadProducts);

  return (
    <Layout>
      <h1>Lots de production</h1>
      {canWrite(session) && products.state.status === 'success' && (
        <LotForm products={products.state.data.content} onCreated={lots.reload} />
      )}
      <section className="card">
        <h2>Lots</h2>
        {lots.state.status === 'loading' && <Loading />}
        {lots.state.status === 'error' && <ProblemMessage error={lots.state.error} />}
        {lots.state.status === 'success' && (
          <table className="table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Produit</th>
                <th>Quantité</th>
                <th>Origine</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              {lots.state.data.content.map((lot) => (
                <tr key={lot.id}>
                  <td>
                    <Link to={`/lots/${lot.id}`}>{lot.lotCode}</Link>
                  </td>
                  <td>{productName(products.state.status === 'success' ? products.state.data.content : [], lot.productId)}</td>
                  <td>{lot.quantity}</td>
                  <td>{lot.originCountry}</td>
                  <td>
                    <LotStatusBadge status={lot.status} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </Layout>
  );
}

function productName(products: Product[], productId: number): string {
  return products.find((product) => product.id === productId)?.name ?? `Produit ${productId}`;
}

function LotForm({ products, onCreated }: { products: Product[]; onCreated: () => void }) {
  const { api } = useApp();
  const [lotCode, setLotCode] = useState('');
  const [productId, setProductId] = useState(products[0]?.id ?? 0);
  const [quantity, setQuantity] = useState(100);
  const [originCountry, setOriginCountry] = useState('TN');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    try {
      await api.createLot({ lotCode, productId, quantity, originCountry });
      setLotCode('');
      onCreated();
    } catch (failure) {
      setError(toApiError(failure));
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="card form-grid" onSubmit={(event) => void onSubmit(event)}>
      <h2>Nouveau lot</h2>
      <label>
        Code du lot
        <input value={lotCode} onChange={(event) => setLotCode(event.target.value.toUpperCase())} placeholder="LOT-2026-010" required />
      </label>
      <label>
        Produit
        <select value={productId} onChange={(event) => setProductId(Number(event.target.value))}>
          {products.map((product) => (
            <option key={product.id} value={product.id}>
              {product.reference} · {product.name}
            </option>
          ))}
        </select>
      </label>
      <label>
        Quantité
        <input type="number" min={1} value={quantity} onChange={(event) => setQuantity(Number(event.target.value))} required />
      </label>
      <label>
        Pays d'origine
        <input value={originCountry} onChange={(event) => setOriginCountry(event.target.value.toUpperCase())} maxLength={2} required />
      </label>
      {error && <ProblemMessage error={error} />}
      <button type="submit" className="button" disabled={pending}>
        {pending ? 'Création…' : 'Créer le lot'}
      </button>
    </form>
  );
}
