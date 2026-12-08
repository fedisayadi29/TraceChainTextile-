import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { CertificateBadge, IntegrityBadge } from './Badges';

describe("badge d'intégrité", () => {
  it('est vert quand la chaîne est intègre', () => {
    render(<IntegrityBadge integrity={{ lotId: 4, valid: true, checkedEvents: 3, firstCorruptedIndex: null, reason: null, verifiedAt: '2026-12-01T10:00:00Z' }} />);

    const badge = screen.getByRole('status');
    expect(badge).toHaveTextContent('Chaîne intègre · 3 maillon(s) vérifié(s)');
    expect(badge).toHaveClass('badge--success');
  });

  it('est rouge et indique le premier maillon corrompu', () => {
    render(
      <IntegrityBadge
        integrity={{ lotId: 4, valid: false, checkedEvents: 2, firstCorruptedIndex: 1, reason: 'contenu du maillon altéré', verifiedAt: '2026-12-01T10:00:00Z' }}
      />,
    );

    const badge = screen.getByRole('status');
    expect(badge).toHaveTextContent('Chaîne corrompue · maillon 1');
    expect(badge).toHaveTextContent('contenu du maillon altéré');
    expect(badge).toHaveClass('badge--danger');
  });
});

describe('badge de certificat', () => {
  it('met en évidence le repli CERTIFICATE_UNVERIFIED', () => {
    render(<CertificateBadge status="CERTIFICATE_UNVERIFIED" />);

    expect(screen.getByText('Certificat non vérifié')).toHaveClass('badge--warning');
  });
});
