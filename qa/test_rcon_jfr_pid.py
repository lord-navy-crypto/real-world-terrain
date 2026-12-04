import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent / "neoforge"))
import rcon_worldgen_smoke


class WorldgenJfrPidTests(unittest.TestCase):
    @patch.object(rcon_worldgen_smoke, "start_worldgen_jfr")
    @patch.object(rcon_worldgen_smoke, "find_game_jvm_pid", return_value="2841")
    def test_active_server_pid_replaces_early_gradle_launcher_pid(
        self, _find_pid, start_jfr
    ):
        selected = rcon_worldgen_smoke.ensure_worldgen_jfr_on_active_pid("2703")
        self.assertEqual(selected, "2841")
        start_jfr.assert_called_once_with("2841")

    @patch.object(rcon_worldgen_smoke, "start_worldgen_jfr")
    @patch.object(rcon_worldgen_smoke, "find_game_jvm_pid", return_value="2703")
    def test_existing_active_pid_is_not_started_twice(self, _find_pid, start_jfr):
        selected = rcon_worldgen_smoke.ensure_worldgen_jfr_on_active_pid("2703")
        self.assertEqual(selected, "2703")
        start_jfr.assert_not_called()

    @patch.object(rcon_worldgen_smoke, "start_worldgen_jfr")
    @patch.object(rcon_worldgen_smoke, "find_game_jvm_pid", return_value=None)
    def test_missing_fresh_probe_preserves_previous_candidate(self, _find_pid, start_jfr):
        selected = rcon_worldgen_smoke.ensure_worldgen_jfr_on_active_pid("2703")
        self.assertEqual(selected, "2703")
        start_jfr.assert_not_called()

    @patch.object(rcon_worldgen_smoke, "start_worldgen_jfr")
    @patch.object(rcon_worldgen_smoke, "find_game_jvm_pid", return_value="2841")
    def test_no_startup_pid_starts_recording_on_active_server(
        self, _find_pid, start_jfr
    ):
        selected = rcon_worldgen_smoke.ensure_worldgen_jfr_on_active_pid(None)
        self.assertEqual(selected, "2841")
        start_jfr.assert_called_once_with("2841")


if __name__ == "__main__":
    unittest.main()
