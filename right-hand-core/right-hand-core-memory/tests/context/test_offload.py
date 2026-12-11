"""Behavior checks for deterministic tool-output compaction."""

import unittest

from context.offload import MIN_BUDGET_CHARS, OffloadResult, compact


def noisy_output() -> str:
    rows = "\n".join(f"row {index}: gradient palette entry {index}" for index in range(40))
    duplicates = "\n".join(["repeated status line"] * 25)
    separators = "\n".join(["-----", "=====", "     "] * 10)
    return f"{rows}\n{duplicates}\n{separators}\ntail marker: done\n{duplicates}"


class CompactTest(unittest.TestCase):
    def test_outputs_within_the_budget_are_returned_unchanged(self):
        text = "line one\nline two"

        result = compact(text, budget_chars=MIN_BUDGET_CHARS)

        self.assertEqual(result.content, text)
        self.assertEqual((result.original_chars, result.compacted_chars), (len(text), len(text)))
        self.assertFalse(result.truncated)
        self.assertEqual(result.score, 10)

    def test_long_outputs_fit_the_budget_and_keep_head_and_tail(self):
        lines = [f"step {index:03d}: rendered canvas frame {index}" for index in range(500)]
        text = "\n".join(lines)

        result = compact(text, budget_chars=800)

        self.assertTrue(result.truncated)
        self.assertEqual(result.original_chars, len(text))
        self.assertEqual(result.compacted_chars, len(result.content))
        self.assertLessEqual(result.compacted_chars, 800)
        self.assertTrue(result.content.startswith("step 000:"))
        self.assertTrue(result.content.rstrip().endswith("rendered canvas frame 499"))
        kept = result.content.splitlines()
        marker = next(line for line in kept if "lines omitted" in line)
        self.assertEqual(marker, f"…[{len(lines) - (len(kept) - 1)} lines omitted]")

    def test_duplicate_and_low_signal_lines_are_dropped(self):
        result = compact(noisy_output(), budget_chars=400)

        self.assertEqual(result.content.count("repeated status line"), 1)
        self.assertNotIn("-----", result.content)
        self.assertNotIn("=====", result.content)
        self.assertIn("tail marker: done", result.content)
        self.assertIn("row 0: gradient palette entry 0", result.content)

    def test_compaction_is_deterministic(self):
        text = noisy_output() + "\n" + "\n".join(f"tail {index}" for index in range(200))

        first = compact(text, budget_chars=500)
        second = compact(text, budget_chars=500)

        self.assertEqual(first, second)

    def test_scores_are_bounded_and_replaceable(self):
        text = "\n".join(f"entry {index}: rendered layer" for index in range(400))

        result = compact(text, budget_chars=MIN_BUDGET_CHARS)

        self.assertGreaterEqual(result.score, 0)
        self.assertLessEqual(result.score, 10)
        self.assertLess(result.score, 10)
        replaced = result.with_score(4)
        self.assertIsInstance(replaced, OffloadResult)
        self.assertEqual(replaced.score, 4)
        self.assertEqual(replaced.content, result.content)
        with self.assertRaises(ValueError):
            result.with_score(11)
        with self.assertRaises(ValueError):
            result.with_score(-1)

    def test_compacted_output_never_exceeds_the_budget(self):
        texts = (
            "\n".join("x" * 90 for _ in range(2)),
            "\n".join(str(index) * 40 for index in range(24)),
            "\n".join(f"entry {index}" for index in range(150)),
            "y" * 4000,
        )

        for budget in (160, 161, 200, 333, 500):
            for text in texts:
                result = compact(text, budget_chars=budget)
                self.assertLessEqual(result.compacted_chars, budget, (budget, len(text)))

    def test_single_line_outputs_keep_both_ends(self):
        text = "BEGIN" + "x" * 5000 + "END"

        result = compact(text, budget_chars=300)

        self.assertLessEqual(result.compacted_chars, 300)
        self.assertTrue(result.content.startswith("BEGIN"))
        self.assertTrue(result.content.endswith("END"))

    def test_invalid_budgets_and_inputs_are_rejected(self):
        with self.assertRaises(ValueError) as too_small:
            compact("text", budget_chars=MIN_BUDGET_CHARS - 1)
        with self.assertRaises(ValueError):
            compact("text", budget_chars=True)
        with self.assertRaises(TypeError):
            compact(b"bytes")  # type: ignore[arg-type]

        self.assertIn(str(MIN_BUDGET_CHARS), str(too_small.exception))


if __name__ == "__main__":
    unittest.main()
