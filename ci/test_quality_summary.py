import tempfile
import unittest
from pathlib import Path
from quality_summary import coverage, tests

class QualitySummaryTest(unittest.TestCase):
    def test_counts_and_missing_or_failed_tests(self):
        with tempfile.TemporaryDirectory() as name:
            directory=Path(name)
            with self.assertRaises(ValueError):
                tests(directory)
            path=directory/"TEST-example.xml"
            path.write_text('<testsuite tests="3" failures="0" errors="0" skipped="1"/>',encoding="utf-8")
            self.assertEqual(3,tests(directory)["tests"])
            path.write_text('<testsuite tests="3" failures="1" errors="0" skipped="0"/>',encoding="utf-8")
            with self.assertRaises(ValueError):
                tests(directory)
            path.write_text('<testsuite tests="1" failures="0" errors="0" skipped="1"/>',encoding="utf-8")
            with self.assertRaises(ValueError):
                tests(directory)

    def test_coverage_requires_real_line_and_branch_counts(self):
        with tempfile.TemporaryDirectory() as name:
            path=Path(name)/"report.xml"
            path.write_text('<report><counter type="LINE" covered="80" missed="20"/><counter type="BRANCH" covered="65" missed="35"/></report>',encoding="utf-8")
            report=coverage(path)
            self.assertEqual(.8,report["LINE"]["ratio"])
            self.assertEqual(.65,report["BRANCH"]["ratio"])
            path.write_text('<report><counter type="LINE" covered="0" missed="0"/></report>',encoding="utf-8")
            with self.assertRaises(ValueError):
                coverage(path)
