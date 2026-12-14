-- Topic 43. Invariant: at least one doctor on call. Snapshot reads let both go off call.
START TRANSACTION;
SELECT COUNT(*) FROM lab04.oncall WHERE shift_id = 1 AND on_call INTO @cnt;
SELECT 't=0 A sees on call' AS step, @cnt AS n;
DO SLEEP(1);
UPDATE lab04.oncall SET on_call = FALSE WHERE doctor = 'alice' AND @cnt >= 2;
COMMIT;
DO SLEEP(1);
-- Fix: lock the rows the decision is based on
UPDATE lab04.oncall SET on_call = TRUE;
START TRANSACTION;
SELECT COUNT(*) FROM lab04.oncall WHERE shift_id = 1 AND on_call FOR UPDATE INTO @cnt;
SELECT 't=2 A (FOR UPDATE) sees on call (expect 2)' AS step, @cnt AS n;
DO SLEEP(1.5);
UPDATE lab04.oncall SET on_call = FALSE WHERE doctor = 'alice' AND @cnt >= 2;
COMMIT;
