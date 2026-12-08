import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { Integrity, Timeline } from '../../api/types';
import { AppProvider } from '../../app/session';
import { TimelineSection } from './TimelineSection';

const TIMELINE: Timeline = {
  lotId: 4,
  lotCode: 'LOT-2026-004',
  events: [
    { eventId: 'e0', type: 'WEAVING', payload: { site: 'Monastir', certificateStatus: 'VERIFIED' }, timestamp: '2026-12-01T09:00:00Z', sequence: 0, previousHash: 'GENESIS', hash: 'a'.repeat(64) },
    { eventId: 'e1', type: 'DYEING', payload: { site: 'Ksar Hellal', certificateStatus: 'CERTIFICATE_UNVERIFIED' }, timestamp: '2026-12-01T09:01:00Z', sequence: 1, previousHash: 'a'.repeat(64), hash: 'b'.repeat(64) },
  ],
};

/** Gateway minimale : GET /integrity renvoie le résultat fourni. */
function gatewayAnswering(integrity: Integrity) {
  return vi.fn<typeof fetch>().mockImplementation(() =>
    Promise.resolve(new Response(JSON.stringify(integrity), { status: 200, headers: { 'Content-Type': 'application/json' } })),
  );
}

function renderTimeline(fetchFn: typeof fetch) {
  return render(
    <AppProvider baseUrl="http://gateway.test" fetchFn={fetchFn}>
      <TimelineSection lotId={4} timeline={{ status: 'success', data: TIMELINE }} />
    </AppProvider>,
  );
}

describe('timeline et vérification d’intégrité', () => {
  it('affiche les maillons dans l’ordre avec le statut du certificat', () => {
    renderTimeline(vi.fn<typeof fetch>());

    const items = screen.getAllByRole('listitem');
    expect(items).toHaveLength(2);
    expect(within(items[0] as HTMLElement).getByText('Tissage')).toBeInTheDocument();
    expect(within(items[1] as HTMLElement).getByText('Certificat non vérifié')).toBeInTheDocument();
  });

  it('affiche un badge vert pour une chaîne intègre', async () => {
    const fetchFn = gatewayAnswering({ lotId: 4, valid: true, checkedEvents: 2, firstCorruptedIndex: null, reason: null, verifiedAt: '2026-12-01T10:00:00Z' });
    renderTimeline(fetchFn);

    await userEvent.setup().click(screen.getByRole('button', { name: "Vérifier l'intégrité" }));

    expect(await screen.findByText('Chaîne intègre · 2 maillon(s) vérifié(s)')).toHaveClass('badge--success');
    expect(fetchFn.mock.calls[0]?.[0]).toBe('http://gateway.test/api/v1/lots/4/integrity');
  });

  it('affiche un badge rouge et surligne le maillon corrompu', async () => {
    renderTimeline(
      gatewayAnswering({ lotId: 4, valid: false, checkedEvents: 2, firstCorruptedIndex: 1, reason: 'contenu du maillon altéré', verifiedAt: '2026-12-01T10:00:00Z' }),
    );

    await userEvent.setup().click(screen.getByRole('button', { name: "Vérifier l'intégrité" }));

    expect(await screen.findByText(/Chaîne corrompue · maillon 1/)).toHaveClass('badge--danger');
    const items = screen.getAllByRole('listitem');
    expect(items[1]).toHaveClass('timeline__item--corrupted');
    expect(items[0]).not.toHaveClass('timeline__item--corrupted');
  });
});
