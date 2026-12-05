-- Демо-карточки из сида и разовые тестовые инициативы. Справочники и модель SAW остаются.
DELETE FROM domain.run_items
WHERE project_id IN (SELECT id FROM domain.projects WHERE code IN ('PRJ-PORTAL', 'PRJ-LEDGER', 'PRJ-JERKMATE', 'PRJ-MAIL1', 'PRJ-MAIL2'));

DELETE FROM domain.scenario_items
WHERE project_id IN (SELECT id FROM domain.projects WHERE code IN ('PRJ-PORTAL', 'PRJ-LEDGER', 'PRJ-JERKMATE', 'PRJ-MAIL1', 'PRJ-MAIL2'));

DELETE FROM domain.project_scores
WHERE project_id IN (SELECT id FROM domain.projects WHERE code IN ('PRJ-PORTAL', 'PRJ-LEDGER', 'PRJ-JERKMATE', 'PRJ-MAIL1', 'PRJ-MAIL2'));

DELETE FROM domain.assessments
WHERE project_id IN (SELECT id FROM domain.projects WHERE code IN ('PRJ-PORTAL', 'PRJ-LEDGER', 'PRJ-JERKMATE', 'PRJ-MAIL1', 'PRJ-MAIL2'));

DELETE FROM domain.project_links
WHERE to_project_id IN (SELECT id FROM domain.projects WHERE code IN ('PRJ-PORTAL', 'PRJ-LEDGER', 'PRJ-JERKMATE', 'PRJ-MAIL1', 'PRJ-MAIL2'));

DELETE FROM domain.projects
WHERE code IN ('PRJ-PORTAL', 'PRJ-LEDGER', 'PRJ-JERKMATE', 'PRJ-MAIL1', 'PRJ-MAIL2');
