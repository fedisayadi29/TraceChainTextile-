// Configuration d'exécution : l'URL de la gateway n'est pas figée au build, elle est lue dans
// /config.js, généré par nginx au démarrage du conteneur (variable GATEWAY_PUBLIC_URL).

declare global {
  interface Window {
    __TRACECHAIN_CONFIG__?: { apiBaseUrl?: string };
  }
}

/** URL de base de l'api-gateway, sans barre oblique finale. */
export function gatewayBaseUrl(): string {
  const url = window.__TRACECHAIN_CONFIG__?.apiBaseUrl;
  if (!url) {
    throw new Error('Configuration absente : /config.js doit définir window.__TRACECHAIN_CONFIG__.apiBaseUrl');
  }
  return url.replace(/\/+$/, '');
}
