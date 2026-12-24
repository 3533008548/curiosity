"""Run the examples independently. Never execute source text from a card."""
from bisect import bisect_right
from collections import Counter
import json
from pathlib import Path
import subprocess
import unittest

ROOT = Path(__file__).parent
ASSETS = ROOT / "cards"


def read(name):
    return json.loads((ASSETS / name).read_text(encoding="utf-8"))


def invoke(*cmd):
    return subprocess.check_output(cmd, timeout=25, cwd=ROOT / "checks", encoding="utf-8").strip()


class IssueTest(unittest.TestCase):
    def test_index(self):
        files = read("issue.json")["files"]
        self.assertEqual(files[0], "dict-get.json")
        self.assertEqual(set(files), {p.name for p in ASSETS.glob("*.json")} - {"issue.json"})
        cards = [read(file) for file in files]
        self.assertEqual(len({c["contentId"] for c in cards}), 12)
        self.assertEqual(Counter(c["template"] for c in cards), {"code-compare": 8, "bug-trace": 1, "story": 3})
        self.assertEqual(Counter(c["language"] for c in cards),
                         {"Python": 6, "TypeScript": 2, "Java": 1, "中国史": 1, "动物行为": 1, "编辑自选": 1})
        for c in cards:
            with self.subTest(card=c["contentId"]):
                self.assertEqual((c["schemaVersion"], c["revision"]), (1, 1))
                self.assertTrue(c["source"]["url"].startswith("https://"))
                self.assertTrue(all(c["source"][k] for k in ("title", "license")))
                if c["template"] == "story":
                    self.assertTrue(all(c[k] for k in ("art", "caption", "answer", "note", "detail")))
                elif c["template"] == "code-compare":
                    self.assertIn(c["function"], c["expression"])
                    self.assertEqual(len({v["id"] for v in c["cases"]}), 2)
                    self.assertTrue(all(v["reason"] for v in c["cases"]))

    def compare(self, name, setup, expr, pairs):
        card = read(name + ".json")
        self.assertEqual((card["setup"], card["expression"]), (setup, expr))
        self.assertEqual([(case["input"], case["result"]) for case in card["cases"]], pairs)

    def test_delete_second_line(self):
        def result(omit):
            cart = saved = [1]
            if not omit:
                cart = cart.copy()
            cart.append(2)
            return str(saved)
        self.assertEqual(read("python.copy.json")["omitLine"], 2)
        self.compare("python.copy", "cart = saved = {input}", "cart = cart.copy()\ncart.append(2)\nsaved",
                     [("[1]", result(omit)) for omit in (False, True)])

    def test_bisect_and_locator(self):
        source = read("python.bisect.json")["source"]
        self.assertEqual(source["lines"], [37, 43])
        self.assertEqual(source["url"], f"https://github.com/{source['project']}/blob/"
                         f"{source['version']}/{source['file']}#L37-L43")
        self.compare("python.bisect", "scores = [3, 7, 7, 9]\nx = {input}", "bisect_right(scores, x)",
                     [(str(x), str(bisect_right([3, 7, 7, 9], x))) for x in (7, 2)])

    def test_strip_and_truth(self):
        self.compare("python.rstrip", "name = {input}", 'name.rstrip(".txt")',
                     [(json.dumps(s), json.dumps(s.rstrip(".txt"))) for s in ("map.txt", "text.txt")])
        self.assertEqual("text.txt".removesuffix(".txt"), "text")
        self.compare("python.all", "passed = {input}", "all(passed)",
                     [(str(a), str(all(a))) for a in ([], [True, False])])

    def test_unequal_zip(self):
        def collect(strict):
            try:
                return str(list(zip("甲乙丙", [1, 2], strict=strict)))
            except ValueError:
                return "ValueError"
        self.compare("python.zip", 'names = "甲乙丙"\nseats = [1, 2]\ncheck = {input}',
                     "list(zip(names, seats, strict=check))", [(str(b), collect(b)) for b in (False, True)])

    def test_typescript_with_node_24(self):
        a, b, c, d = json.loads(invoke("node", "typescript.ts"))
        self.compare("typescript.volume", "const saved = {input}", "saved ?? 50",
                     [("0", str(a)), ("null", str(b))])
        self.compare("typescript.sort", "const ids = [2, 10, 3]\nconst by = {input}", "ids.sort(by)",
                     [("undefined", str(c)), ("(a: number, b: number) => a - b", str(d))])

    def test_two_java_threads(self):
        traces = read("java.last-seat.json")["traces"]
        self.assertEqual([t["id"] for t in traces], ["race", "locked"])
        self.assertNotIn("synchronized", traces[0]["code"])
        self.assertIn("synchronized (lock)", traces[1]["code"])
        who = {"甲": "A", "乙": "B"}
        expected = [f"{who[actor]},{left},{sold}" for t in traces for actor, _, left, sold in t["steps"]]
        self.assertEqual(len(expected), 12)
        self.assertEqual(invoke("java", "SeatDemo.java").splitlines(), expected)
