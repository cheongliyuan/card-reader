#!/usr/bin/env python3
"""
Tiny local server for viewing EMV TLV dumps sent from the cardreader app.

Usage:
    adb reverse tcp:8000 tcp:8000
    python3 tools/emv_dump_server.py
"""
import json
from datetime import datetime
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

DELIMITER = "|" * 80
DUMPS_DIR = Path(__file__).resolve().parent.parent / "dumps"


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length)

        timestamp = datetime.now().strftime("%Y-%m-%d_%H%M%S_%f")

        print("\n" * 10)
        print(DELIMITER)
        try:
            data = json.loads(body)
            pretty = json.dumps(data, indent=2)
            print(pretty)
        except json.JSONDecodeError:
            pretty = body.decode(errors="replace")
            print(pretty)
        print(DELIMITER)

        DUMPS_DIR.mkdir(parents=True, exist_ok=True)
        out_file = DUMPS_DIR / f"emv_{timestamp}.json"
        out_file.write_text(pretty)
        print(f"Saved to {out_file}")

        self.send_response(200)
        self.end_headers()

    def log_message(self, format, *args):
        pass


if __name__ == "__main__":
    server = HTTPServer(("0.0.0.0", 8000), Handler)
    print(f"Listening on :8000 for EMV dumps, saving to {DUMPS_DIR} (Ctrl+C to stop)...")
    server.serve_forever()
