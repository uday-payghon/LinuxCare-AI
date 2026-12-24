import json
from io import BytesIO
import time
import unittest
from unittest.mock import patch

from monitor import Monitor, linux_packages, mac_memory
from server import make_handler


class AgentTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.token = "test-only-local-agent-token"
        cls.monitor = Monitor()
        cls.handler = make_handler(cls.monitor, cls.token)
        time.sleep(0.25)

    def request(self, path, token):
        incoming = f"GET {path} HTTP/1.0\r\nAuthorization: Bearer {token}\r\n\r\n"
        output = BytesIO()

        class MemoryRequest:
            def makefile(self, mode, *_):
                if mode == "rb":
                    return BytesIO(incoming.encode())
                raise AssertionError(f"Unexpected mode: {mode}")

            def sendall(self, data):
                output.write(data)

        self.handler(MemoryRequest(), ("127.0.0.1", 0), None)
        headers, _, body = output.getvalue().partition(b"\r\n\r\n")
        return int(headers.split()[1]), json.loads(body)

    def test_agent_requires_token(self):
        self.assertEqual(401, self.request("/v1/snapshot", "incorrect")[0])

    def test_snapshot_contains_cpu_and_disk_metrics(self):
        with patch.object(self.monitor, "memory", return_value=(1000, 500, 0, 0)):
            status, data = self.request("/v1/snapshot", self.token)
        self.assertEqual(200, status, data)
        self.assertTrue(0 <= data["cpuPercent"] <= 100)
        self.assertGreater(data["ram"]["totalBytes"], 0)
        self.assertGreater(data["disk"]["totalBytes"], 0)
        self.assertTrue(data["host"]["hostname"])

    def test_processes_and_packages(self):
        with patch("monitor.run", return_value="  42 22.0 11.0 /usr/bin/example app\n"):
            status, data = self.request("/v1/processes", self.token)
        self.assertEqual(200, status, data)
        self.assertGreater(data["total"], 0)
        self.assertLessEqual(len(data["items"]), 100)
        status, data = self.request("/v1/packages", self.token)
        self.assertEqual(200, status, data)
        self.assertEqual(data["total"], len(data["items"]))

    def test_macos_memory_parses_units(self):
        with patch("monitor.run", side_effect=[
            "Mach Virtual Memory Statistics: (page size of 16384 bytes)\nPages free: 2.\n",
            "65536", "total = 2.00M used = 1.00M",
        ]):
            self.assertEqual((65536, 32768, 2097152, 1048576), mac_memory())

    def test_unrecognized_route(self):
        self.assertEqual(404, self.request("/v1/run", self.token)[0])

    def test_dpkg_includes_installed_and_held_packages(self):
        with patch("monitor.shutil.which", return_value="/usr/bin/dpkg-query"), patch(
            "monitor.run", return_value="ii \tfirst\t1.0\nhi \tsecond\t2.0\nrc \tremoved\t3.0\n"
        ):
            manager, packages = linux_packages()
        self.assertEqual("dpkg", manager)
        self.assertEqual(["first", "second"], [row["name"] for row in packages])


if __name__ == "__main__":
    unittest.main()
