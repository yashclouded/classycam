import unittest

import numpy as np

from histogram import cdf, histogram_lut
from paired import IDENTITY, fit, patches, score, split


class CalibrationTest(unittest.TestCase):
    def test_histogram_layout(self):
        ramp = np.repeat(np.arange(256, dtype=np.uint8).reshape(16, 16, 1), 3, axis=2)
        table = histogram_lut(cdf(ramp), cdf(ramp))
        self.assertEqual(table.nbytes, 33 ** 3 * 3)
        np.testing.assert_allclose(table, IDENTITY, atol=.51)

    def test_group_leaks(self):
        rows = [dict(group=k, source=k + "1", target=k + "2", split=k)
                for k in ("train", "validation", "test")]
        self.assertEqual(len(split(rows)["validation"]), 1)
        with self.assertRaises(ValueError):
            split(rows + [dict(group="TRAIN", split="test", source="a", target="b")])
        with self.assertRaises(ValueError):
            split(rows + [dict(group="new", split="test", source="train1", target="b")])

    def test_shifted_chart(self):
        def chart(seed):
            rng = np.random.default_rng(seed)
            tiles = rng.integers(40, 201, size=(22, 30, 3), dtype=np.uint8)
            source = tiles.repeat(23, axis=0).repeat(23, axis=1)
            target = np.roll(source + np.uint8([14, 4, 1]), (6, -9), axis=(0, 1))
            mask = np.zeros(source.shape[:2], np.uint8)
            mask[:, :300] = 255
            with self.assertRaises(ValueError):
                patches(source, np.zeros_like(target))
            return patches(source, target, mask)

        train, test = chart(1), chart(2)
        self.assertGreater(len(train[0]), 32)
        self.assertTrue(test[2].any())
        self.assertEqual(score([test], None)["skinPairs"], 1)
        lut = fit([train], 2.)
        baseline, fitted = score([test]), score([test], lut)
        self.assertLess(fitted["meanDE00"], baseline["meanDE00"] * .3)
        self.assertLess(fitted["skinDE00"], baseline["skinDE00"] * .3)
        plain = score([(test[0], test[1], np.zeros_like(test[2]))], lut)
        self.assertIsNone(plain["skinDE00"])


if __name__ == "__main__":
    unittest.main()
