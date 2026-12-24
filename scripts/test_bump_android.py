import unittest

from bump_android import bump


class AndroidVersionTest(unittest.TestCase):
    source = '        versionCode = 9\n        versionName = "1.2.9"\n'

    def test_release_types(self):
        for kind, expected in [("patch", "1.2.10"), ("minor", "1.3.0"), ("major", "2.0.0")]:
            with self.subTest(kind=kind):
                text, version, code = bump(self.source, "v1.2.9", kind)
                self.assertEqual((version, code), (expected, 10))
                self.assertEqual(text, f'        versionCode = 10\n        versionName = "{expected}"\n')

    def test_stale_release(self):
        with self.assertRaises(ValueError):
            bump(self.source, "v1.2.10", "patch")
