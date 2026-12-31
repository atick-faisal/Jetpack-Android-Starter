"""Ensure the demo boundary gate fails on new demo coupling and turns off with its list file."""

from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from check_demo_boundary import BOUNDARY, RULE, check

SCRIPT = Path(__file__).with_name("check_demo_boundary.py")
DEMO_TEST = "feature/sample/src/test/kotlin/SampleViewModelTest.kt"
LIST = """
paths = ["feature/sample/*"]
types = ["SampleDao"]
allowed = ["docs/guide.md"]
"""


class DemoBoundaryTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def write(self, file, text):
        path = self.root / file
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def errors(self, file, text, allowed=()):
        self.write(file, text)
        boundary = {"paths": ["feature/sample/*"], "types": ["SampleDao"], "allowed": allowed}
        return check([file], self.root, boundary)

    def run_script(self):
        return subprocess.run([sys.executable, SCRIPT], cwd=self.root, capture_output=True, text=True)

    def test_unlisted_test_under_a_demo_path_fails(self):
        self.assertEqual(self.errors(DEMO_TEST, "class Any"), [f"{DEMO_TEST}: tests demo code"])

    def test_every_test_source_set_is_checked(self):
        for source_set in ("test", "testDebug", "androidTest", "androidTestDebug", "screenshotTest"):
            with self.subTest(source_set):
                file = f"core/room/src/{source_set}/kotlin/AnyTest.kt"
                self.assertEqual(self.errors(file, "SampleDao()"), [f"{file}: names demo code (SampleDao)"])

    def test_unlisted_doc_naming_a_demo_type_fails(self):
        self.assertEqual(
            self.errors("docs/data.md", "Call `SampleDao`, then SampleDao."),
            ["docs/data.md: names demo code (SampleDao)"],
        )

    def test_listed_files_pass(self):
        self.assertEqual(self.errors(DEMO_TEST, "SampleDao()", allowed=[DEMO_TEST]), [])
        self.assertEqual(self.errors("docs/a/plan.md", "SampleDao", allowed=["docs/a/*"]), [])

    def test_longer_names_and_production_code_pass(self):
        self.assertEqual(self.errors("docs/data.md", "MySampleDao and SampleDaoFactory"), [])
        self.assertEqual(self.errors("core/room/src/main/kotlin/Database.kt", "SampleDao"), [])
        self.assertEqual(self.errors("feature/sample/src/main/kotlin/Screen.kt", "SampleDao"), [])

    def test_script_reports_an_unstaged_file_and_quotes_the_rule(self):
        subprocess.run(["git", "init", "--quiet"], cwd=self.root, check=True)
        self.write(BOUNDARY, LIST)
        self.write("docs/guide.md", "SampleDao")
        self.assertEqual(self.run_script().returncode, 0)
        self.write("docs/new.md", "SampleDao")
        result = self.run_script()
        self.assertEqual(result.returncode, 1)
        self.assertIn("docs/new.md: names demo code (SampleDao)", result.stdout)
        self.assertIn(RULE, result.stdout)

    def test_script_passes_without_the_list_file(self):
        self.write("docs/new.md", "SampleDao")
        result = self.run_script()
        self.assertEqual(result.returncode, 0, result.stderr)


if __name__ == "__main__":
    unittest.main()
