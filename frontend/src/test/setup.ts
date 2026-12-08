import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';

// jsdom n'implémente pas les URL objet (utilisées pour afficher le PNG du QR code)
if (!('createObjectURL' in URL)) {
  Object.assign(URL, {
    createObjectURL: () => 'blob:qr-de-test',
    revokeObjectURL: () => undefined,
  });
}

// Démonte les composants entre deux tests et remet l'URL à la racine.
afterEach(() => {
  cleanup();
  window.history.replaceState(null, '', '/');
});
