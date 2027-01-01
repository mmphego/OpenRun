import os
from pathlib import Path
import subprocess
import tempfile
import textwrap
import unittest

class DebugArtifactTest(unittest.TestCase):
    def test_workflow_names_real_debug_artifact(self):
        workflow = (Path(__file__).resolve().parents[2] / ".github/workflows/ci.yml").read_text()
        snippet = workflow.split("python3 - <<'PYCODE'", 1)[1].split("PYCODE", 1)[0]
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            apk = root / "app/build/outputs/apk/debug"
            apk.mkdir(parents=True)
            (apk / "fixture.apk").write_bytes(b"fixture")
            (apk / "output-metadata.json").write_text(
                '{"elements":[{"versionName":"1.7.3","outputFile":"fixture.apk"}]}')
            result = root / "output"
            subprocess.run(["python3", "-c", textwrap.dedent(snippet)], cwd=root,
                           env=dict(os.environ, GITHUB_OUTPUT=str(result)), check=True)
            self.assertEqual(result.read_text().strip(), "name=OpenRun-1.7.3-debug.apk")
            self.assertEqual((root / "build/ci-artifacts/OpenRun-1.7.3-debug.apk").read_bytes(), b"fixture")
