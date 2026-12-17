"""Numerical tests for source grouping and the optional photo vote."""
import sys
import unittest
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from photo_support import PhotoSupport


class SupportTests(unittest.TestCase):
    def setUp(self):
        self.groups = np.array([["a", "1"], ["a", "2"], ["b", "3"], ["b", "4"],
                                ["c", "5"], ["c", "6"]])
        self.query = np.array([1., 0.])
        self.scores = np.array([.82, .78, .92, .87, .60, .51])
        self.prob = np.array([.45, .41, .14])

    def bank(self):
        vectors = np.column_stack([self.scores, np.sqrt(1 - self.scores**2)])
        return PhotoSupport(vectors, self.groups, ["a", "b", "c"])

    def test_two_sources_can_resolve_close_call(self):
        result, disputed = self.bank().refine(self.query, self.prob, .9, True)
        self.assertFalse(disputed)
        self.assertEqual(result.argmax(), 1)
        self.assertAlmostEqual(result.sum(), 1.)
        self.assertEqual(self.prob.argmax(), 0)

    def test_single_example_or_excluded_source_cannot_confirm(self):
        result, _ = self.bank().excluding({"4"}).refine(self.query, self.prob, .9, True)
        np.testing.assert_array_equal(result, self.prob)
        self.scores[3] = .75
        result, _ = self.bank().refine(self.query, self.prob, .9, True)
        np.testing.assert_array_equal(result, self.prob)

    def test_duplicate_group_is_invalid(self):
        self.groups[3] = self.groups[2]
        with self.assertRaises(ValueError):
            self.bank()

    def test_cannot_promote_third_choice(self):
        self.scores[4:] = [.99, .98]
        result, _ = self.bank().refine(self.query, self.prob, .9, True)
        np.testing.assert_array_equal(result, self.prob)

    def test_cannot_lift_low_confidence_above_the_floor(self):
        prob = np.array([.34, .33, .33])
        result, _ = self.bank().refine(self.query, prob, .9, True)
        np.testing.assert_array_equal(result, prob)

    def test_unrelated_neighbor_alone_does_not_veto(self):
        self.scores[4:] = [.99, .98]
        _, disputed = self.bank().refine(self.query, self.prob, .9, False)
        self.assertFalse(disputed)

    def test_disagreement_withholds_only_weak_confirmation(self):
        for mass, expected in ((.8, True), (.99, False)):
            prob = np.array([.55, .28, .17])
            result, disputed = self.bank().refine(self.query, prob, mass, False)
            self.assertEqual(disputed, expected)
            np.testing.assert_array_equal(result, prob)


if __name__ == "__main__":
    unittest.main()
