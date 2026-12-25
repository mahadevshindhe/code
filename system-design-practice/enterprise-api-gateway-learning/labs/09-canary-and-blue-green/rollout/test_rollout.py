"""Run with: python -m unittest discover rollout"""
import tomllib
import unittest
from pathlib import Path
from unittest import mock

import rollout
from rollout import Health, evaluate

LIMITS = tomllib.loads(Path(__file__).with_name("thresholds.toml").read_text(encoding="utf-8"))
STABLE = Health(requests=4000, error_ratio=0.001, p95=0.100)


class EvaluateTest(unittest.TestCase):

    def verdict(self, requests=300, error_ratio=0.001, p95=0.100, stable=STABLE):
        return evaluate(Health(requests, error_ratio, p95), stable, LIMITS)

    def test_healthy_canary_is_promoted(self):
        self.assertEqual("ok", self.verdict())

    def test_errors_and_latency_cause_a_rollback(self):
        self.assertEqual("rollback", self.verdict(error_ratio=0.10))
        self.assertEqual("rollback", self.verdict(p95=0.400))

    def test_missing_data_is_never_a_success(self):
        self.assertEqual("wait", evaluate(None, STABLE, LIMITS))
        self.assertEqual("wait", self.verdict(stable=None))
        self.assertEqual("wait", self.verdict(p95=None))

    def test_too_few_requests_do_not_promote(self):
        self.assertEqual("wait", self.verdict(requests=199))
        self.assertEqual("wait", self.verdict(requests=10, error_ratio=1.0))

    def test_tiny_latency_differences_are_ignored(self):
        self.assertEqual("ok", evaluate(Health(300, 0, 0.004), Health(4000, 0, 0.002), LIMITS))


class RunTest(unittest.TestCase):

    def run_with(self, observations):
        with mock.patch.object(rollout, "set_weight") as set_weight, \
                mock.patch.object(rollout, "observe", side_effect=observations):
            try:
                code = rollout.run(LIMITS)
            except RuntimeError:
                code = "raised"
        return code, [call.args[0] for call in set_weight.call_args_list]

    def test_promotes_step_by_step(self):
        self.assertEqual((0, [5, 25, 50, 100]), self.run_with([(True, STABLE)] * 4))

    def test_rolls_back_at_the_first_violation(self):
        self.assertEqual((1, [5, 25, 0]), self.run_with([(True, STABLE), (False, STABLE)]))

    def test_rolls_back_when_the_script_fails(self):
        self.assertEqual(("raised", [5, 0]), self.run_with(RuntimeError("boom")))


if __name__ == "__main__":
    unittest.main()
