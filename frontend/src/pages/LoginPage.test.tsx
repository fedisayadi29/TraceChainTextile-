import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { createFakeGateway, TEST_CREDENTIALS } from '../test/fakeGateway';

describe('page de connexion', () => {
  it('redirige un écran protégé vers la connexion', async () => {
    window.history.replaceState(null, '', '/lots');
    const gateway = createFakeGateway();

    render(<App baseUrl="http://gateway.test" fetchFn={gateway.fetchFn} />);

    expect(await screen.findByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/login');
  });

  it('obtient un jeton puis affiche les lots avec le rôle', async () => {
    window.history.replaceState(null, '', '/login');
    const gateway = createFakeGateway();
    const user = userEvent.setup();
    render(<App baseUrl="http://gateway.test" fetchFn={gateway.fetchFn} />);

    await user.type(screen.getByLabelText('Identifiant'), TEST_CREDENTIALS.manufacturer.username);
    await user.type(screen.getByLabelText('Mot de passe'), TEST_CREDENTIALS.manufacturer.password);
    await user.click(screen.getByRole('button', { name: 'Se connecter' }));

    expect(await screen.findByRole('heading', { name: 'Lots de production' })).toBeInTheDocument();
    expect(screen.getByText('MANUFACTURER')).toBeInTheDocument();
    expect(await screen.findByText('LOT-2026-004')).toBeInTheDocument();
    // Les appels protégés portent le jeton obtenu
    expect(gateway.calls.find((call) => call.path.startsWith('/api/v1/lots'))?.authorization).toBe('Bearer jeton-fabricant');
  });

  it('affiche le ProblemDetail en cas de mauvais mot de passe', async () => {
    window.history.replaceState(null, '', '/login');
    const gateway = createFakeGateway();
    const user = userEvent.setup();
    render(<App baseUrl="http://gateway.test" fetchFn={gateway.fetchFn} />);

    await user.type(screen.getByLabelText('Identifiant'), 'fabricant');
    await user.type(screen.getByLabelText('Mot de passe'), 'mauvais');
    await user.click(screen.getByRole('button', { name: 'Se connecter' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Non authentifié (401)');
    expect(alert).toHaveTextContent('identifiant ou mot de passe incorrect');
    expect(window.location.pathname).toBe('/login');
  });
});
