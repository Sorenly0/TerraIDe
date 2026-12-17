import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from photo_archive import check_archive, organize


class ArchiveTests(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.rows = []
        for i, split in enumerate(("train", "train_extra", "test", "new_test", "pending_review",
                                   "excluded_wrong_subject", "outside_test", "outside_train")):
            key = "outside" if split.startswith("outside_") else "baton"
            path = Path("dataset/photos") / key / f"{i}.jpg"
            (self.root / path).parent.mkdir(exist_ok=True, parents=True)
            (self.root / path).write_bytes(bytes([i]))
            self.rows.append(dict(id=str(i), category=key, image=str(path), split=split))

    def test_move_only_held_photos(self):
        before = [r.copy() for r in self.rows]
        self.assertEqual(organize(self.rows, self.root), 2)
        self.assertEqual(before, self.rows)
        self.assertEqual(organize(self.rows, self.root, True), 2)
        self.assertEqual(json.loads((self.root / "dataset/manifest.json").read_text()), self.rows)
        for i, row in enumerate(self.rows):
            self.assertEqual((self.root / row["image"]).read_bytes(), bytes([i]))
            if i in (4, 5):
                self.assertEqual(row["image"], f'dataset/photos/outside/{row["split"]}/baton/{i}.jpg')
                self.assertFalse((self.root / before[i]["image"]).exists())
            else:
                self.assertEqual(row, before[i])
        self.assertEqual(organize(self.rows, self.root, True), 0)
        for split in ("train", "weak_train", "outside_train", "test"):
            self.rows[4]["split"] = split
            with self.assertRaises(ValueError):
                check_archive(self.rows)

    def test_collision_prevents_all_moves(self):
        path = self.root / "dataset/photos/outside/excluded_wrong_subject/baton/5.jpg"
        path.parent.mkdir(parents=True)
        path.write_bytes(b"existing")
        with self.assertRaises(ValueError):
            organize(self.rows, self.root, True)
        self.assertEqual(path.read_bytes(), b"existing")
        self.assertTrue(all((self.root / row["image"]).exists() for row in self.rows))


if __name__ == "__main__":
    unittest.main()
