"""Check the real agent, authenticated API, history and offline assistant."""
from base64 import b64encode
from http.cookiejar import CookieJar
import json
import os
import time
from urllib.error import HTTPError, URLError
from urllib.request import HTTPCookieProcessor, ProxyHandler, Request, build_opener

api_port = os.environ.get("LINUXCARE_API_PORT", "8080")
agent_url = os.environ.get(
    "LINUXCARE_AGENT_URL", f"http://127.0.0.1:{os.environ.get('LINUXCARE_AGENT_PORT', '8765')}"
).rstrip("/")
api_url = f"http://127.0.0.1:{api_port}"
opener = build_opener(ProxyHandler({}), HTTPCookieProcessor(CookieJar()))
account = os.environ.get("LINUXCARE_USERNAME", "operator") + ":" + os.environ["LINUXCARE_PASSWORD"]
auth = {"Authorization": "Basic " + b64encode(account.encode()).decode()}


def get_json(url, headers, body=None):
    with opener.open(Request(url, data=body, headers=headers), timeout=12) as response:
        return json.load(response)


def verify():
    with opener.open(api_url + "/", timeout=12) as response:
        dashboard = response.read().decode("utf-8")
        assert response.status == 200 and 'id="root"' in dashboard and '/assets/' in dashboard
    try:
        get_json(api_url + "/api/overview", {})
    except HTTPError as error:
        assert error.code == 401, f"Expected unauthenticated dashboard request to return 401, got {error.code}"
    else:
        raise AssertionError("Authenticated dashboard endpoint was accessible without credentials")
    snapshot = get_json(agent_url + "/v1/snapshot", {
        "Authorization": "Bearer " + os.environ["LINUXCARE_AGENT_TOKEN"],
    })
    overview = {}
    for _ in range(12):
        overview = get_json(api_url + "/api/overview", auth)
        if overview["agentStatus"] == "online":
            break
        time.sleep(1)
    current = overview["snapshot"]
    assert overview["agentStatus"] == "online", "Backend has not connected to the agent"
    assert current["host"] == snapshot["host"]
    assert current["ram"]["totalBytes"] > 0 and current["disk"]["totalBytes"] > 0
    assert get_json(api_url + "/api/history", auth), "Expected stored metric samples"
    assert get_json(api_url + "/api/processes", auth)["total"] > 0
    packages = get_json(api_url + "/api/packages", auth)
    assert packages["total"] == len(packages["items"])
    csrf = get_json(api_url + "/api/csrf", auth)
    answer = get_json(
        api_url + "/api/assistant",
        {**auth, csrf["headerName"]: csrf["token"], "Content-Type": "application/json"},
        b'{"question":"What should I check when the disk is full?","useProvider":false}',
    )
    assert answer["mode"] == "offline" and "Storage.md" in answer["sources"], answer["mode"]
    settings = get_json(api_url + "/api/settings", auth)
    assert settings["sampleMillis"] >= 1000
    assert any(row["kind"] == "assistant" for row in get_json(api_url + "/api/activity", auth))
    assert get_json(api_url + "/openapi.json", {})["openapi"] == "3.1.0"
    print("Smoke checks passed: host metrics, process and package inventory, auth, history, assistant and OpenAPI.")


if __name__ == "__main__":
    try:
        verify()
    except (URLError, AssertionError, KeyError) as error:
        raise SystemExit(f"Smoke check failed: {error}")
