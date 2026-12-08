-- =====================================================================
-- Démonstration de fraude : falsifie un maillon de la chaîne de traçabilité.
--
-- Cible : le maillon de séquence 1 (deuxième opération) du lot le plus récemment
-- modifié dans trace-db. Le lieu de fabrication déclaré est remplacé par une usine
-- non déclarée, directement en base, sans passer par le service.
-- Prérequis : au moins deux opérations enregistrées sur ce lot.
--
-- Exécution (stack Docker Compose démarrée) :
--   docker compose exec -T trace-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/tamper.sql
-- Ensuite, « Vérifier l'intégrité » (VerifyChain) renvoie valid=false et
-- first_corrupted_index=1, et tout nouvel ajout sur ce lot est refusé (FAILED_PRECONDITION).
-- =====================================================================
UPDATE trace_event
SET payload = (payload::jsonb || '{"site": "Usine non declaree"}'::jsonb)::text
WHERE lot_id = (SELECT lot_id FROM lot_chain ORDER BY updated_at DESC LIMIT 1)
  AND sequence = 1
RETURNING lot_id, sequence, event_type, payload;
