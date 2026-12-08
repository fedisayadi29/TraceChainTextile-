import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { createFakeGateway, TEST_CREDENTIALS } from './test/fakeGateway';

/**
 * Parcours complet contre la gateway simulée : connexion, création de lot, opérations (dont
 * une avec repli CERTIFICATE_UNVERIFIED), timeline, intégrité valide puis falsifiée, rappel,
 * page publique ouverte sans connexion. Chaque étape vérifie l'appel HTTP réellement envoyé.
 */
describe('parcours complet du fabricant', () => {
  it('de la connexion au passeport public d’un lot rappelé', async () => {
    window.history.replaceState(null, '', '/login');
    const gateway = createFakeGateway();
    const user = userEvent.setup();
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const { unmount } = render(<App baseUrl="http://gateway.test" fetchFn={gateway.fetchFn} />);

    // 1. Connexion
    await user.type(screen.getByLabelText('Identifiant'), TEST_CREDENTIALS.manufacturer.username);
    await user.type(screen.getByLabelText('Mot de passe'), TEST_CREDENTIALS.manufacturer.password);
    await user.click(screen.getByRole('button', { name: 'Se connecter' }));
    await screen.findByRole('heading', { name: 'Lots de production' });

    // 2. Création d'un lot, puis ouverture de sa fiche
    await user.type(await screen.findByLabelText('Code du lot'), 'lot-2026-050');
    await user.click(screen.getByRole('button', { name: 'Créer le lot' }));
    await user.click(await screen.findByRole('link', { name: 'LOT-2026-050' }));
    expect(await screen.findByRole('heading', { name: 'LOT-2026-050' })).toBeInTheDocument();
    expect(window.location.pathname).toMatch(/^\/lots\/\d+$/);

    // 3. Opération certifiée : organisme joignable -> VERIFIED
    const form = screen.getByRole('form', { name: 'Nouvelle opération' });
    await user.type(within(form).getByLabelText('Site'), 'Atelier de tissage - Monastir');
    await user.type(within(form).getByLabelText('Certificat (facultatif)'), 'gots-2026-0001');
    await user.click(within(form).getByRole('button', { name: "Enregistrer l'opération" }));
    expect(await within(form).findByText('Certificat vérifié')).toBeInTheDocument();
    expect(gateway.calls.at(-3)?.body).toEqual({ type: 'WEAVING', site: 'Atelier de tissage - Monastir', certificateId: 'GOTS-2026-0001' });

    // 4. compliance-service arrêté : l'opération est enregistrée avec le flag CERTIFICATE_UNVERIFIED
    gateway.stopCompliance();
    await user.selectOptions(within(form).getByLabelText('Type'), 'DYEING');
    await user.clear(within(form).getByLabelText('Site'));
    await user.type(within(form).getByLabelText('Site'), 'Teinturerie - Ksar Hellal');
    await user.type(within(form).getByLabelText('Certificat (facultatif)'), 'OEKO-2026-0012');
    await user.click(within(form).getByRole('button', { name: "Enregistrer l'opération" }));
    expect(await within(form).findByText(/n'a pas pu être vérifié/)).toBeInTheDocument();

    // 5. Timeline rechargée et intégrité vérifiée (badge vert)
    const timeline = screen.getByRole('region', { name: 'Timeline' });
    expect(await within(timeline).findByText('Teinture')).toBeInTheDocument();
    await user.click(within(timeline).getByRole('button', { name: "Vérifier l'intégrité" }));
    expect(await within(timeline).findByText('Chaîne intègre · 2 maillon(s) vérifié(s)')).toBeInTheDocument();

    // 6. Falsification simulée (tamper.sql) : badge rouge sur le maillon 1
    gateway.tamper(1);
    await user.click(within(timeline).getByRole('button', { name: "Vérifier l'intégrité" }));
    expect(await within(timeline).findByText(/Chaîne corrompue · maillon 1/)).toHaveClass('badge--danger');

    // 7. Rappel du lot
    const recall = screen.getByRole('form', { name: 'Rappel du lot' });
    await user.type(within(recall).getByLabelText('Motif'), 'Défaut de teinture détecté par la marque');
    await user.click(within(recall).getByRole('button', { name: 'Rappeler le lot' }));
    expect(await screen.findByText('Rappelé')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Nouvelle opération' })).not.toBeInTheDocument();

    // 8. Page publique ouverte directement par URL, sans connexion (cible du QR code)
    unmount();
    window.history.replaceState(null, '', '/p/LOT-2026-050');
    render(<App baseUrl="http://gateway.test" fetchFn={gateway.fetchFn} />);
    expect(await screen.findByText("Ce lot a fait l'objet d'un rappel.")).toBeInTheDocument();
    expect(screen.getByText('Défaut de teinture détecté par la marque')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'T-shirt coton biologique' })).toBeInTheDocument();
    expect(await screen.findByRole('img', { name: 'QR code de la page du lot LOT-2026-050' })).toHaveAttribute(
      'src',
      expect.stringMatching(/^data:image\/svg\+xml/),
    );
    const publicCall = gateway.calls.at(-1);
    expect(publicCall?.path).toBe('/public/passport/LOT-2026-050');
    expect(publicCall?.authorization).toBeNull();
  });

  it('un auditeur consulte mais ne voit aucun formulaire d’écriture', async () => {
    window.history.replaceState(null, '', '/login');
    const gateway = createFakeGateway();
    const user = userEvent.setup();
    render(<App baseUrl="http://gateway.test" fetchFn={gateway.fetchFn} />);

    await user.type(screen.getByLabelText('Identifiant'), TEST_CREDENTIALS.auditor.username);
    await user.type(screen.getByLabelText('Mot de passe'), TEST_CREDENTIALS.auditor.password);
    await user.click(screen.getByRole('button', { name: 'Se connecter' }));
    await user.click(await screen.findByRole('link', { name: 'LOT-2026-004' }));

    expect(await screen.findByRole('heading', { name: 'LOT-2026-004' })).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Nouvelle opération' })).not.toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Rappel du lot' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: "Vérifier l'intégrité" })).toBeInTheDocument();
  });
});
