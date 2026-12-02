#!/usr/bin/env python3
"""Local demo only. No authentication; binds loopback, never the public network."""
import argparse
import json
import sqlite3
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse


def serve(host="127.0.0.1", port=8765, database="bugs.sqlite3"):
    with sqlite3.connect(database) as db:
        db.executescript("""
            CREATE TABLE IF NOT EXISTS bugs (id TEXT PRIMARY KEY, body TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS mutations (revision TEXT PRIMARY KEY, body TEXT NOT NULL);
        """)
    class Handler(BaseHTTPRequestHandler):
        def respond(self, status, body):
            payload = json.dumps(body).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)

        def do_GET(self):
            path = urlparse(self.path).path
            if path == "/health":
                return self.respond(200, {"status": "ok"})
            if path != "/bugs":
                return self.respond(404, {"error": "Not found"})
            with sqlite3.connect(database) as db:
                bugs = [json.loads(row[0]) for row in db.execute("SELECT body FROM bugs ORDER BY id")]
                for bug in bugs: bug.setdefault("createdAt", 0)
            self.respond(200, bugs)

        def do_PUT(self):
            path = urlparse(self.path).path
            if not path.startswith("/bugs/"):
                return self.respond(404, {"error": "Not found"})
            try:
                size = int(self.headers.get("Content-Length", "0"))
                if not 0 < size <= 65536:
                    return self.respond(413, {"error": "Request too large or empty"})
                bug = json.loads(self.rfile.read(size))
                assert isinstance(bug, dict)
                for field in ("id", "title", "description", "status", "priority", "revision"):
                    assert isinstance(bug.get(field), str)
                assert bug["id"] and path == "/bugs/" + bug["id"]
                assert bug["revision"] and bug["title"].strip()
                assert bug["status"] in ("Open", "In progress", "Closed")
                assert bug["priority"] in ("Low", "Medium", "High")
                assert isinstance(bug.get("deleted"), bool)
            except (ValueError, AssertionError, TypeError):
                return self.respond(400, {"error": "Invalid bug"})
            with sqlite3.connect(database, timeout=10) as db:
                db.execute("BEGIN IMMEDIATE")
                replay = db.execute("SELECT body FROM mutations WHERE revision=?", (bug["revision"],)).fetchone()
                if replay:
                    old = json.loads(replay[0])
                    if old["id"] != bug["id"]:
                        return self.respond(409, {"error": "Revision reused"})
                    return self.respond(200, old)
                current = db.execute("SELECT body FROM bugs WHERE id=?", (bug["id"],)).fetchone()
                # Server arrival order wins; a pending local edit intentionally wins on upload.
                result = {key: bug[key] for key in ("id", "title", "description", "status", "priority", "revision", "deleted")}
                result["createdAt"] = json.loads(current[0]).get("createdAt", 0) if current else bug.get("createdAt", 0)
                result["version"] = json.loads(current[0])["version"] + 1 if current else 1
                result["dirty"] = False
                body = json.dumps(result)
                db.execute("INSERT OR REPLACE INTO bugs VALUES (?, ?)", (bug["id"], body))
                db.execute("INSERT INTO mutations VALUES (?, ?)", (bug["revision"], body))
            self.respond(200, result)

    return ThreadingHTTPServer((host, port), Handler)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--db", default="bugs.sqlite3")
    args = parser.parse_args()
    server = serve(port=args.port, database=args.db)
    print(f"BugTracker demo API: http://127.0.0.1:{server.server_port}", flush=True)
    server.serve_forever()
