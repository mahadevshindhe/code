DO SLEEP(0.3);
START TRANSACTION;
SELECT COUNT(*) FROM lab04.oncall WHERE shift_id = 1 AND on_call INTO @cnt;
SELECT 't=0.3 B sees on call' AS step, @cnt AS n;
DO SLEEP(1);
UPDATE lab04.oncall SET on_call = FALSE WHERE doctor = 'bob' AND @cnt >= 2;
COMMIT;
SELECT 't=1.3 B: doctors on call now (expect 0: invariant BROKEN)' AS step, SUM(on_call) AS n FROM lab04.oncall;
DO SLEEP(1.5);
START TRANSACTION;
SELECT COUNT(*) FROM lab04.oncall WHERE shift_id = 1 AND on_call FOR UPDATE INTO @cnt;   -- waits for A
SELECT 't=3.5 B (FOR UPDATE) sees on call after waiting (expect 1)' AS step, @cnt AS n;
UPDATE lab04.oncall SET on_call = FALSE WHERE doctor = 'bob' AND @cnt >= 2;
COMMIT;
SELECT 'B: doctors on call now (expect 1: invariant kept)' AS step, SUM(on_call) AS n FROM lab04.oncall;
