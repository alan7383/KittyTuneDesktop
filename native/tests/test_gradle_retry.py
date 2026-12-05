import os
import subprocess
import tempfile
import unittest
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
RETRY_SCRIPT = REPO_ROOT / "scripts/gradle-retry.sh"


class GradleRetryTest(unittest.TestCase):
    def _run_with_mock_gradle(self, script_body: str, args=None, max_attempts="3"):
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            mock_gradle = tmp_path / "mock-gradlew.sh"
            count_file = tmp_path / "count"
            args_log = tmp_path / "args.log"
            mock_gradle.write_text(script_body, encoding="utf-8")
            env = os.environ.copy()
            env.update(
                GRADLE_CMD=str(mock_gradle),
                GRADLE_RETRY_ATTEMPTS=max_attempts,
                GRADLE_RETRY_DELAY_SECONDS="0",
                MOCK_COUNT_FILE=str(count_file),
                MOCK_ARGS_LOG=str(args_log),
            )
            proc = subprocess.run(
                ["bash", str(RETRY_SCRIPT), *(args or ["classes", "-PdesktopOnly=true"])],
                env=env,
                capture_output=True,
                text=True,
                check=False,
            )
            calls = args_log.read_text(encoding="utf-8").splitlines() if args_log.exists() else []
            return proc, calls

    def test_retries_transient_plugin_portal_failure_with_refresh_dependencies(self):
        mock = """#!/usr/bin/env bash
count=0
if [ -f "$MOCK_COUNT_FILE" ]; then count=$(cat "$MOCK_COUNT_FILE"); fi
count=$((count + 1))
echo "$count" > "$MOCK_COUNT_FILE"
printf '%s\n' "$*" >> "$MOCK_ARGS_LOG"
if [ "$count" -eq 1 ]; then
  echo "Plugin [id: 'org.gradle.toolchains.foojay-resolver-convention', version: '1.0.0'] was not found in any of the following sources:" >&2
  exit 1
fi
echo "BUILD SUCCESSFUL"
"""
        proc, calls = self._run_with_mock_gradle(mock)
        self.assertEqual(proc.returncode, 0, proc.stderr)
        self.assertEqual(
            calls,
            [
                "classes -PdesktopOnly=true",
                "--refresh-dependencies classes -PdesktopOnly=true",
            ],
        )

    def test_does_not_retry_non_transient_build_failure(self):
        mock = """#!/usr/bin/env bash
printf '%s\n' "$*" >> "$MOCK_ARGS_LOG"
echo "e: Main.kt:12:5 Unresolved reference 'foo'." >&2
exit 1
"""
        proc, calls = self._run_with_mock_gradle(mock)
        self.assertEqual(proc.returncode, 1)
        self.assertEqual(calls, ["classes -PdesktopOnly=true"])

    def test_stops_after_max_attempts_on_persistent_network_failure(self):
        mock = """#!/usr/bin/env bash
printf '%s\n' "$*" >> "$MOCK_ARGS_LOG"
echo "Could not GET 'https://plugins.gradle.org/m2/foo.pom'. Received status code 503" >&2
exit 2
"""
        proc, calls = self._run_with_mock_gradle(mock, max_attempts="3")
        self.assertEqual(proc.returncode, 2)
        self.assertEqual(len(calls), 3)


if __name__ == "__main__":
    unittest.main()
