"""Check only the known expressions. Never execute code from a card."""

import json
import unittest
from pathlib import Path

CARDS = Path(__file__).parent / "cards"


class DictGetTest(unittest.TestCase):
    def test_contract(self):
        card = json.loads((CARDS / "dict-get.json").read_text(encoding="utf-8"))
        self.assertEqual((1, "python.dict-get", 1, "code-compare"),
                         tuple(card[k] for k in ("schemaVersion", "contentId", "revision", "template")))
        self.assertEqual(card["expression"], 'user.get("name", "匿名")')
        self.assertEqual(card["function"], "get")
        self.assertEqual(card["source"]["url"], "https://docs.python.org/3/library/stdtypes.html#dict.get")
        self.assertTrue(card["source"]["license"])
        self.assertEqual([case["id"] for case in card["cases"]], ["missing", "none"])
        for case, user in zip(card["cases"], [{}, {"name": None}], strict=True):
            with self.subTest(case=case["id"]):
                self.assertEqual(case["input"], json.dumps(user).replace("null", "None"))
                result = user.get("name", "匿名")
                self.assertEqual(case["result"], "None" if result is None else json.dumps(result, ensure_ascii=False))
                self.assertTrue(case["reason"])

    def test_existing_falsy_values_are_preserved(self):
        for value in [None, "", 0, False]:
            self.assertIs({"name": value}.get("name", "匿名"), value)


if __name__ == "__main__":
    unittest.main()
