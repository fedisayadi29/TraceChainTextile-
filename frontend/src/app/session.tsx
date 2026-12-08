import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';
import { createApiClient } from '../api/client';
import { endpoints, type Endpoints } from '../api/endpoints';
import type { Role, TokenResponse } from '../api/types';

/** Session de l'utilisateur : le jeton n'est gardé qu'en mémoire (perdu au rechargement de la page). */
export interface Session {
  username: string;
  token: string;
  roles: Role[];
}

interface AppContextValue {
  session: Session | null;
  api: Endpoints;
  signIn: (username: string, token: TokenResponse) => void;
  signOut: () => void;
}

const AppContext = createContext<AppContextValue | null>(null);

interface AppProviderProps {
  baseUrl: string;
  fetchFn?: typeof fetch;
  children: ReactNode;
}

export function AppProvider({ baseUrl, fetchFn, children }: AppProviderProps) {
  const [session, setSession] = useState<Session | null>(null);

  const signOut = useCallback(() => setSession(null), []);

  const signIn = useCallback((username: string, token: TokenResponse) => {
    setSession({ username, token: token.accessToken, roles: token.roles });
  }, []);

  // Client recréé à chaque connexion / déconnexion : il porte le jeton de la session courante
  const token = session?.token ?? null;
  const api = useMemo(
    () =>
      endpoints(
        createApiClient({
          baseUrl,
          fetchFn,
          getToken: () => token,
          // Jeton expiré ou refusé : retour à l'écran de connexion
          onUnauthorized: signOut,
        }),
      ),
    [baseUrl, fetchFn, token, signOut],
  );

  const value = useMemo(() => ({ session, api, signIn, signOut }), [session, api, signIn, signOut]);
  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
}

export function useApp(): AppContextValue {
  const context = useContext(AppContext);
  if (!context) {
    throw new Error('useApp doit être utilisé sous <AppProvider>');
  }
  return context;
}

/** Vrai si l'utilisateur connecté peut écrire (rôle MANUFACTURER). */
export function canWrite(session: Session | null): boolean {
  return session?.roles.includes('MANUFACTURER') ?? false;
}
