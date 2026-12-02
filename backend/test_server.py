import json
import tempfile
import threading
import unittest
import urllib.request
import urllib.error
from server import serve

class BackendTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.server = serve(port=0, database=self.tmp.name + "/test.sqlite3")
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.url = "http://127.0.0.1:" + str(self.server.server_port)
    def tearDown(self):
        self.server.shutdown(); self.server.server_close(); self.thread.join(); self.tmp.cleanup()
    def get(self):
        return json.load(urllib.request.urlopen(self.url + "/bugs"))
    def put(self, bug):
        request = urllib.request.Request(self.url + "/bugs/" + bug["id"], data=json.dumps(bug).encode(), headers={"Content-Type":"application/json"}, method="PUT")
        return json.load(urllib.request.urlopen(request))
    def bug(self):
        return dict(id="test-1",title="Crash",description="Steps",status="Open",priority="High",revision="r1",deleted=False)
    def test_create_update_delete_and_idempotent_retry(self):
        bug = self.bug()
        self.assertEqual(self.get(), [])
        first = self.put(bug)
        self.assertEqual(first["version"], 1)
        self.assertEqual(self.put(bug), first)
        bug.update(title="Fixed crash", status="Closed", revision="r2")
        self.assertEqual(self.put(bug)["version"], 2)
        bug.update(deleted=True, revision="r3")
        self.assertTrue(self.put(bug)["deleted"])
        self.assertEqual(self.get()[0]["version"], 3)
        # A delayed duplicate must not resurrect an old record.
        self.put(self.bug())
        self.assertTrue(self.get()[0]["deleted"])
    def test_invalid_status_rejected(self):
        bug=self.bug(); bug["status"]="invalid"
        with self.assertRaises(urllib.error.HTTPError) as error: self.put(bug)
        self.assertEqual(error.exception.code, 400)
    def test_persistence_after_server_restart(self):
        self.put(self.bug())
        self.server.shutdown(); self.server.server_close(); self.thread.join()
        self.server=serve(port=0, database=self.tmp.name + "/test.sqlite3")
        self.thread=threading.Thread(target=self.server.serve_forever, daemon=True); self.thread.start()
        self.url="http://127.0.0.1:" + str(self.server.server_port)
        self.assertEqual(self.get()[0]["title"], "Crash")

if __name__ == "__main__": unittest.main(verbosity=2)
