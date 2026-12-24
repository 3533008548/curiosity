"""Keep the public editor checks aligned with the installed examples. No network."""
import json
from pathlib import Path
import re
import unittest


ROOT = Path(__file__).parent


def load(path):
    return json.loads((ROOT / path).read_text(encoding="utf-8"))


class EditorExamples(unittest.TestCase):
    def test_editor_examples(self):
        checks = load("checks/editor.json")
        self.assertEqual(len(checks), 12)
        cards = {c["contentId"]: c for c in (load("cards/" + f) for f in load("cards/issue.json")["files"])}
        for i, check in enumerate(checks, 1):
            with self.subTest(example=i):
                c = cards[check["card"]]
                self.assertEqual(check["revision"], c["revision"])
                self.assertTrue(check["question"].strip())
                evidence = re.compile(check["evidence"])
                if c["template"] == "bug-trace":
                    trace = next(t for t in c["traces"] if t["id"] == check["example"])
                    self.assertIn(check["step"], range(len(trace["steps"])))
                    code = trace["code"]
                else:
                    cases = {v["id"]: v for v in c["cases"]}
                    case = cases[check["example"]]
                    self.assertEqual(check["step"], 0)
                    code = c.get("setup", "user = {input}") + "\n" + c["expression"]
                    if i == 2:  # Counterfactual question about omitting line 2.
                        self.assertEqual(c["omitLine"], check["line"])
                        case = cases["alias"]
                    if i <= 10:
                        self.assertRegex(case["result"], evidence)
                self.assertIn(check["line"], range(1, len(code.splitlines()) + 1))
        self.assertRegex("单机锁不能保证多台服务器互斥", checks[10]["evidence"])
        self.assertRegex("本例没有提供数据库记录", checks[11]["evidence"])
