"""One local Codex turn. The JVM keeps stdin open until completion or cancellation."""
import json
import os
from pathlib import Path
import shutil
import signal
import subprocess
import sys
import tempfile
import threading

LIMIT = 65536


def stop(proc):
    if os.name == "posix":
        try:
            os.killpg(proc.pid, signal.SIGKILL)
        except ProcessLookupError:
            pass
    else:
        proc.kill()
    proc.wait()


def run(request, cwd, cancelled):
    executable = request.get("executable") or shutil.which("codex") or str(Path.home() / ".local/bin/codex")
    cmd = [executable, "exec", "--ephemeral", "--skip-git-repo-check", "--ignore-user-config",
           "--no-subagents", "--sandbox", "read-only", "--color", "never",
           "-c", 'web_search="disabled"', "-c", 'approval_policy="never"',
           "-c", "project_doc_max_bytes=0", "-o", "answer.txt"]
    for feature in ("shell_tool", "apps", "plugins", "hooks", "js_repl", "multi_agent"):
        cmd.extend(["--disable", feature])
    if not request.get("model"):
        return {"error": "InvalidRequest"}
    cmd.extend(["--model", request["model"]])
    if request.get("schema") is not None:
        (cwd / "schema.json").write_text(json.dumps(request["schema"]), encoding="utf-8")
        cmd.extend(["--output-schema", "schema.json"])
    env = {k: v for k, v in os.environ.items()
           if k in ("HOME", "USERPROFILE", "PATH", "TMP", "TEMP", "LANG", "SYSTEMROOT", "SystemRoot",
                    "CODEX_HOME", "CODEX_API_KEY", "OPENAI_API_KEY", "APPDATA", "LOCALAPPDATA",
                    "SSL_CERT_FILE", "XDG_RUNTIME_DIR", "NODE_EXTRA_CA_CERTS")
           or k.lower() in ("https_proxy", "http_proxy", "no_proxy", "all_proxy")}
    with (cwd / "errors").open("wb") as errors:
        proc = subprocess.Popen(cmd + ["-"], cwd=cwd, stdin=subprocess.PIPE, stdout=subprocess.DEVNULL,
                                stderr=errors, env=env, start_new_session=os.name == "posix")
        try:
            proc.stdin.write(request["prompt"].encode("utf-8"))
            proc.stdin.close()
            while proc.poll() is None:
                if cancelled.wait(0.1):
                    return {"error": "Cancelled"}
        finally:
            if proc.poll() is None:
                stop(proc)
    if proc.returncode:
        # Do not return raw CLI diagnostics: they can include the entire prompt.
        with (cwd / "errors").open("rb") as f:
            f.seek(max(0, f.seek(0, 2) - 8192))
            log = f.read().lower()
        if any(code in log for code in (b"401 unauthorized", b"not logged in", b"authentication failed")):
            return {"error": "Authentication"}
        if any(code in log for code in (b"429 too many", b"usage limit", b"rate limit")):
            return {"error": "RateLimited"}
        if any(code in log for code in (b"502 bad gateway", b"503 service", b"connection reset")):
            return {"error": "Transient"}
        return {"error": "Failed"}
    output = cwd / "answer.txt"
    if not output.is_file() or output.stat().st_size > LIMIT:
        return {"error": "InvalidOutput"}
    return {"text": output.read_text(encoding="utf-8").strip()}


def main():
    request = json.loads(sys.stdin.buffer.readline())
    cancelled = threading.Event()

    def watch():
        os.read(sys.stdin.fileno(), 1)
        cancelled.set()

    threading.Thread(target=watch, daemon=True).start()
    try:
        with tempfile.TemporaryDirectory(prefix="football-ai-") as folder:
            result = run(request, Path(folder), cancelled)
    except FileNotFoundError:
        result = {"error": "Unavailable"}
    except (OSError, UnicodeError):
        result = {"error": "Failed"}
    sys.stdout.buffer.write(json.dumps(result, ensure_ascii=False).encode("utf-8"))


if __name__ == "__main__":
    main()
