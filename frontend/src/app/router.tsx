import { useSyncExternalStore, type MouseEvent, type ReactNode } from 'react';

/** Routes de l'application (routage côté client ; nginx renvoie index.html pour toute URL). */
export type Route =
  | { name: 'login' }
  | { name: 'products' }
  | { name: 'lots' }
  | { name: 'lot'; lotId: number }
  | { name: 'public'; lotCode: string }
  | { name: 'notFound' };

export function parseRoute(pathname: string): Route {
  const path = pathname.replace(/\/+$/, '') || '/';
  if (path === '/' || path === '/lots') {
    return { name: 'lots' };
  }
  if (path === '/login') {
    return { name: 'login' };
  }
  if (path === '/products') {
    return { name: 'products' };
  }
  const lot = /^\/lots\/(\d+)$/.exec(path);
  if (lot?.[1]) {
    return { name: 'lot', lotId: Number(lot[1]) };
  }
  const publicPassport = /^\/p\/([^/]+)$/.exec(path);
  if (publicPassport?.[1]) {
    return { name: 'public', lotCode: decodeURIComponent(publicPassport[1]) };
  }
  return { name: 'notFound' };
}

const NAVIGATION_EVENT = 'tracechain:navigate';

export function navigate(path: string): void {
  window.history.pushState(null, '', path);
  window.dispatchEvent(new Event(NAVIGATION_EVENT));
}

function subscribe(onChange: () => void): () => void {
  window.addEventListener('popstate', onChange);
  window.addEventListener(NAVIGATION_EVENT, onChange);
  return () => {
    window.removeEventListener('popstate', onChange);
    window.removeEventListener(NAVIGATION_EVENT, onChange);
  };
}

/** Chemin courant, mis à jour sur navigation interne et boutons précédent / suivant. */
export function usePathname(): string {
  return useSyncExternalStore(subscribe, () => window.location.pathname);
}

interface LinkProps {
  to: string;
  className?: string;
  children: ReactNode;
}

/** Lien interne : navigation sans rechargement (clic molette / Ctrl+clic conservés). */
export function Link({ to, className, children }: LinkProps) {
  function onClick(event: MouseEvent<HTMLAnchorElement>) {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
      return;
    }
    event.preventDefault();
    navigate(to);
  }
  return (
    <a href={to} className={className} onClick={onClick}>
      {children}
    </a>
  );
}
