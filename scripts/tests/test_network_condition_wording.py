import ast
import pathlib
import unittest


class NetworkConditionWordingTest(unittest.TestCase):
    def test_emulator_uses_the_same_headline_as_production(self):
        script = pathlib.Path("scripts/check-network-conditions-emulator.py").read_text(encoding="utf-8")
        tree = ast.parse(script)
        value = next(node.value.value for node in tree.body if isinstance(node, ast.Assign)
                     and any(isinstance(t, ast.Name) and t.id == "UNUSABLE" for t in node.targets))
        policy = pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/core/net/NetworkCondition.kt").read_text(encoding="utf-8")
        self.assertIn(f'NetworkConditionLevel.UNUSABLE -> "{value}"', policy)

    def test_reason_detection_accepts_bulleted_compose_semantics(self):
        tree = ast.parse(pathlib.Path("scripts/check-network-conditions-emulator.py").read_text(encoding="utf-8"))
        fn = next(n for n in tree.body if isinstance(n, ast.FunctionDef) and n.name == "is_network_reason")
        namespace = {}
        exec(compile(ast.Module(body=[fn], type_ignores=[]), "<test>", "exec"), namespace)
        check = namespace["is_network_reason"]
        for prefix in ("", "• "):
            self.assertTrue(check(prefix + "Android обнаружил страницу входа в сеть."))
            self.assertTrue(check(prefix + "Android не подтвердил доступ в интернет."))
            self.assertFalse(check(prefix + "Android не сообщает об ограничениях сети."))


if __name__ == "__main__":
    unittest.main()
