"""Serve read-only monitoring data to a local, authenticated Spring backend."""
from hmac import compare_digest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import subprocess

from monitor import Monitor


def make_handler(monitor, token):
    routes = {
        "/v1/snapshot": monitor.snapshot,
        "/v1/processes": monitor.processes,
        "/v1/packages": monitor.packages,
    }
    authorization = f"Bearer {token}".encode("utf-8")

    class Handler(BaseHTTPRequestHandler):
        def reply(self, status, data):
            body = json.dumps(data, allow_nan=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self):
            supplied = self.headers.get("Authorization", "").encode("utf-8")
            if not compare_digest(supplied, authorization):
                self.reply(401, {"error": "Unauthorized"})
                return
            action = routes.get(self.path)
            if action is None:
                self.reply(404, {"error": "No such agent endpoint"})
                return
            try:
                result = action()
            except (OSError, ValueError, KeyError, TypeError, subprocess.SubprocessError) as error:
                self.log_error("Collection failed on %s: %s", self.path, type(error).__name__)
                self.reply(503, {"error": "Host data is currently unavailable"})
                return
            self.reply(200, result)

    return Handler


def main():
    token = os.environ.get("LINUXCARE_AGENT_TOKEN", "")
    if len(token) < 24 or not token.isascii() or not token.isprintable():
        raise SystemExit("Set LINUXCARE_AGENT_TOKEN to at least 24 printable ASCII characters.")
    port = int(os.environ.get("LINUXCARE_AGENT_PORT", "8765"))
    with ThreadingHTTPServer(("127.0.0.1", port), make_handler(Monitor(), token)) as server:
        print(f"LinuxCare AI agent on http://127.0.0.1:{server.server_port}", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    main()
