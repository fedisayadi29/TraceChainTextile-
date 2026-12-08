import { useCallback, useEffect, useState } from 'react';
import { toApiError, type ApiError } from '../api/client';

export type ResourceState<T> =
  | { status: 'loading' }
  | { status: 'success'; data: T }
  | { status: 'error'; error: ApiError };

/**
 * Charge une ressource et expose son état (chargement, succès, erreur). `load` doit être
 * mémorisé (useCallback) : il est rappelé quand il change ou quand `reload` est invoqué.
 */
export function useResource<T>(load: () => Promise<T>): { state: ResourceState<T>; reload: () => void } {
  const [version, setVersion] = useState(0);
  const [state, setState] = useState<ResourceState<T>>({ status: 'loading' });

  useEffect(() => {
    let active = true;
    load().then(
      (data) => {
        if (active) {
          setState({ status: 'success', data });
        }
      },
      (error: unknown) => {
        if (active) {
          setState({ status: 'error', error: toApiError(error) });
        }
      },
    );
    return () => {
      active = false;
    };
  }, [load, version]);

  // Rechargement sans démonter l'écran : les données affichées restent visibles jusqu'à
  // l'arrivée des nouvelles (sinon le formulaire et son message de résultat disparaîtraient)
  const reload = useCallback(() => {
    setState((current) => (current.status === 'success' ? current : { status: 'loading' }));
    setVersion((current) => current + 1);
  }, []);

  return { state, reload };
}
