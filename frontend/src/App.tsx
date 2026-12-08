import { useEffect } from 'react';
import { navigate, parseRoute, usePathname } from './app/router';
import { AppProvider, useApp } from './app/session';
import { Layout } from './components/Layout';
import { LoginPage } from './pages/LoginPage';
import { LotsPage } from './pages/LotsPage';
import { ProductsPage } from './pages/ProductsPage';
import { PublicPassportPage } from './pages/PublicPassportPage';
import { LotDetailPage } from './pages/lot/LotDetailPage';

interface AppProps {
  /** URL de l'api-gateway (seul service appelé par le frontend). */
  baseUrl: string;
  /** Remplaçable dans les tests. */
  fetchFn?: typeof fetch;
}

export function App({ baseUrl, fetchFn }: AppProps) {
  return (
    <AppProvider baseUrl={baseUrl} fetchFn={fetchFn}>
      <Routes />
    </AppProvider>
  );
}

function Routes() {
  const route = parseRoute(usePathname());
  const { session } = useApp();
  const needsLogin = route.name !== 'public' && route.name !== 'login' && session === null;

  // Écran protégé sans session : redirection vers la connexion (la page publique reste ouverte)
  useEffect(() => {
    if (needsLogin) {
      navigate('/login');
    }
  }, [needsLogin]);

  if (route.name === 'public') {
    return <PublicPassportPage lotCode={route.lotCode} />;
  }
  if (route.name === 'login' || needsLogin) {
    return <LoginPage />;
  }
  switch (route.name) {
    case 'products':
      return <ProductsPage />;
    case 'lot':
      return <LotDetailPage lotId={route.lotId} />;
    case 'notFound':
      return (
        <Layout>
          <h1>Page introuvable</h1>
        </Layout>
      );
    default:
      return <LotsPage />;
  }
}
