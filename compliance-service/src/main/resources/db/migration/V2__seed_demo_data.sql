-- Données de démonstration (organisme fictif). Cas couverts par VerifyCertificate :
--   GOTS-2026-0001, OEKO-2026-0105 : valides ;
--   OEKO-2023-0007                  : expiré  -> faute CERTIFICATE_EXPIRED ;
--   GOTS-2024-0042                  : révoqué -> réponse valid=false ;
--   tout autre identifiant          : inconnu -> faute CERTIFICATE_NOT_FOUND (ex. FAKE-0000).

INSERT INTO certificate (certificate_id, issuer, expiry_date, revoked) VALUES
    ('GOTS-2026-0001', 'Organisme de certification simulé - textile biologique', DATE '2027-06-30', FALSE),
    ('OEKO-2026-0105', 'Organisme de certification simulé - substances nocives', DATE '2028-03-31', FALSE),
    ('OEKO-2023-0007', 'Organisme de certification simulé - substances nocives', DATE '2025-12-31', FALSE),
    ('GOTS-2024-0042', 'Organisme de certification simulé - textile biologique', DATE '2027-01-31', TRUE);

INSERT INTO supplier (supplier_id, name, country, declaration_date) VALUES
    ('SUP-001', 'Filature du Sahel', 'TN', DATE '2026-09-15'),
    ('SUP-002', 'Lainière de Kasserine', 'TN', DATE '2026-10-02'),
    ('SUP-003', 'Tissage du Nord', 'FR', DATE '2026-08-20');

INSERT INTO declared_material (supplier_id, position, name, percentage, origin_country) VALUES
    ('SUP-001', 0, 'Coton biologique', 95.00, 'EG'),
    ('SUP-001', 1, 'Élasthanne', 5.00, 'TR'),
    ('SUP-002', 0, 'Laine', 100.00, 'TN'),
    ('SUP-003', 0, 'Lin', 70.00, 'FR'),
    ('SUP-003', 1, 'Coton', 30.00, NULL);
