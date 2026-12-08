-- Données de démonstration (fictives) : 3 produits et 4 lots.
-- Les opérations de fabrication de ces lots vivent dans le trace-service (chaîne hachée).

INSERT INTO product (reference, name, composition, created_at) VALUES
    ('TSH-COT-001', 'T-shirt coton biologique', '100% coton biologique', TIMESTAMPTZ '2026-11-02 08:00:00+00'),
    ('JEA-DEN-002', 'Jean denim stretch', '98% coton, 2% elasthanne', TIMESTAMPTZ '2026-11-02 08:05:00+00'),
    ('CHM-LIN-003', 'Chemise lin', '100% lin', TIMESTAMPTZ '2026-11-02 08:10:00+00');

INSERT INTO lot (lot_code, product_id, quantity, origin_country, status, created_at) VALUES
    ('LOT-2026-001', (SELECT id FROM product WHERE reference = 'TSH-COT-001'), 1200, 'TN', 'SHIPPED',
     TIMESTAMPTZ '2026-11-03 09:00:00+00'),
    ('LOT-2026-002', (SELECT id FROM product WHERE reference = 'TSH-COT-001'), 800, 'TN', 'IN_PRODUCTION',
     TIMESTAMPTZ '2026-11-10 09:00:00+00'),
    ('LOT-2026-003', (SELECT id FROM product WHERE reference = 'JEA-DEN-002'), 500, 'TN', 'IN_PRODUCTION',
     TIMESTAMPTZ '2026-11-12 09:00:00+00'),
    ('LOT-2026-004', (SELECT id FROM product WHERE reference = 'CHM-LIN-003'), 300, 'TN', 'IN_PRODUCTION',
     TIMESTAMPTZ '2026-11-15 09:00:00+00');
