import ast
import subprocess
import types
import unittest
from pathlib import Path
from unittest.mock import Mock


class VolumeWaitTest(unittest.TestCase):
    def setUp(self):
        source = Path(__file__).resolve().parents[2] / "scripts/check-linux-dbus.py"
        tree = ast.parse(source.read_text(encoding="utf-8"))
        functions = [node for node in ast.walk(tree) if isinstance(node, ast.FunctionDef)
                     and node.name in ("eventually", "volume_changed")]
        self.assertEqual(len(functions), 2)
        self.props = Mock()
        self.props.Get.return_value = 0.37
        self.process = Mock()
        self.process.poll.return_value = None
        self.cli = Mock(return_value="0.370000\n")
        self.now = 0.0
        def sleep(seconds):
            self.now += seconds
        namespace = {
            "props": self.props, "process": self.process,
            "PLAYER": "org.mpris.MediaPlayer2.Player",
            "subprocess": types.SimpleNamespace(check_output=self.cli),
            "time": types.SimpleNamespace(monotonic=lambda: self.now, sleep=sleep),
        }
        # Importing the complete script would require a running GTK/D-Bus environment.
        exec(compile(ast.Module(body=functions, type_ignores=[]), str(source), "exec"), namespace)
        self.check = namespace["volume_changed"]
        self.eventually = namespace["eventually"]

    def test_stale_independent_client_is_not_ready(self):
        self.cli.return_value = "1.000000\n"
        self.assertFalse(self.check())

    def test_both_clients_must_see_requested_volume(self):
        self.assertTrue(self.check())
        self.cli.assert_called_once_with(["playerctl", "-p", "kittytune", "volume"],
                                         text=True, timeout=5)

    def test_direct_dbus_mismatch_does_not_run_cli(self):
        self.props.Get.return_value = 1.0
        self.assertFalse(self.check())
        self.cli.assert_not_called()

    def test_delayed_player_handoff_is_observed(self):
        self.cli.side_effect = ["1.000000", "1.000000", "0.370000"]
        self.eventually(self.check, 2)
        self.assertEqual(self.cli.call_count, 3)

    def test_permanent_mismatch_still_fails(self):
        self.cli.return_value = "1.000000"
        with self.assertRaisesRegex(AssertionError, "Timed out"):
            self.eventually(self.check, 2)

    def test_crashed_app_fails_immediately(self):
        self.process.poll.return_value = -11
        with self.assertRaisesRegex(AssertionError, "-11"):
            self.check()
        self.cli.assert_not_called()

    def test_cli_failure_is_not_swallowed(self):
        self.cli.side_effect = subprocess.CalledProcessError(1, "playerctl")
        with self.assertRaises(subprocess.CalledProcessError):
            self.check()


if __name__ == "__main__":
    unittest.main()
