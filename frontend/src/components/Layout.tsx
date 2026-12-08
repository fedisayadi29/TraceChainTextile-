import type { ReactNode } from 'react';
import { Link, navigate } from '../app/router';
import { useApp } from '../app/session';

/** Mise en page des écrans authentifiés : en-tête, navigation, utilisateur et rôle. */
export function Layout({ children }: { children: ReactNode }) {
  const { session, signOut } = useApp();
  return (
    <div className="app">
      <header className="header">
        <Link to="/lots" className="header__brand">
          TraceChain <span>Textile</span>
        </Link>
        <nav className="header__nav" aria-label="Navigation principale">
          <Link to="/lots">Lots</Link>
          <Link to="/products">Produits</Link>
        </nav>
        {session && (
          <div className="header__user">
            <span>
              {session.username} · <em>{session.roles.join(', ')}</em>
            </span>
            <button
              type="button"
              className="button button--ghost"
              onClick={() => {
                signOut();
                navigate('/login');
              }}
            >
              Déconnexion
            </button>
          </div>
        )}
      </header>
      <main className="main">{children}</main>
    </div>
  );
}
