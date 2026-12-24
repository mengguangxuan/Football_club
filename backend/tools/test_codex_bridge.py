"""Exercise CLI transport with a local stub, without credentials or network calls."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest


@unittest.skipUnless(os.name == "posix", "Run the CLI stub on Linux/WSL")
class BridgeTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.stub = Path(folder.name) / "stub"
        self.marker = Path(folder.name) / "started"
        self.stub.write_text("""#!/usr/bin/env python3
import json, os, sys, time
from pathlib import Path
args = sys.argv
assert args[args.index("--model")+1] == "gpt-6-luna"
assert "--ephemeral" in args and "read-only" in args
assert "--ignore-user-config" in args and "shell_tool" in args
assert "FOOTBALL_DB_PATH" not in os.environ
prompt = sys.stdin.read()
if prompt == "fail":
    sys.exit("private request data 401 unauthorized")
if prompt == "wait":
    Path(__file__).with_name("started").write_text(str(Path.cwd()))
    time.sleep(15)
assert json.loads(Path("schema.json").read_text())["type"] == "object"
Path(args[args.index("-o")+1]).write_text(prompt)
""", encoding="utf-8")
        self.stub.chmod(0o700)

    def start(self, text):
        proc = subprocess.Popen([sys.executable, str(Path(__file__).with_name("codex_bridge.py"))],
                                stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                env=dict(os.environ, FOOTBALL_DB_PATH="private"))
        self.addCleanup(proc.stdout.close)
        self.addCleanup(proc.stdin.close)
        self.addCleanup(lambda: proc.kill() if proc.poll() is None else None)
        payload = dict(model="gpt-6-luna", executable=str(self.stub), prompt=text, schema={"type": "object"})
        proc.stdin.write(json.dumps(payload).encode() + b"\n")
        proc.stdin.flush()
        return proc

    def test_roundtrip(self):
        prompt = "转会\n$() ' \""
        proc = self.start(prompt)
        self.assertEqual(proc.wait(timeout=5), 0)
        self.assertEqual(json.load(proc.stdout), {"text": prompt})

    def test_redaction(self):
        proc = self.start("fail")
        self.assertEqual(proc.wait(timeout=5), 0)
        self.assertEqual(json.load(proc.stdout), {"error": "Authentication"})

    def test_cancel(self):
        proc = self.start("wait")
        for _ in range(200):
            if self.marker.exists() and self.marker.stat().st_size:
                break
            time.sleep(.01)
        cwd = Path(self.marker.read_text())
        proc.stdin.close()
        self.assertEqual(proc.wait(timeout=5), 0)
        self.assertEqual(json.load(proc.stdout), {"error": "Cancelled"})
        self.assertFalse(cwd.exists())
