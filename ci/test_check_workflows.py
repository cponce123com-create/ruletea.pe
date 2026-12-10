import unittest
from check_workflows import validate_text

class WorkflowPinTest(unittest.TestCase):
    def test_immutable_sha_and_subpath_are_accepted(self):
        sha="a"*40
        self.assertEqual(2,validate_text("    - uses: actions/checkout@"+sha+" # v4\n    uses: gradle/actions/setup-gradle@"+sha+"\n"))
    def test_moving_tag_and_branch_are_rejected(self):
        for value in ("actions/checkout@v4","owner/action@main","docker://image:latest","owner/action@${{ inputs.ref }}","./local"):
            with self.subTest(value=value),self.assertRaises(ValueError):
                validate_text("    - uses: "+value)
