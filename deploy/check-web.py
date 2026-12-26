"""Read-only smoke checks for the VM or a local SSH tunnel."""
import json
import re
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener


client = build_opener(ProxyHandler({}))


def fetch(origin, path, *types):
    req = Request(origin + path, headers={"Origin": origin})
    with client.open(req, timeout=10) as response:
        if response.geturl() != req.full_url or response.headers.get_content_type() not in types:
            raise SystemExit(f"Unexpected redirect or content type at {req.full_url}")
        body = response.read()
        if not body:
            raise SystemExit(f"Empty response at {req.full_url}")
        return body


def check_site(port, route, title):
    origin = f"http://127.0.0.1:{port}"
    index = fetch(origin, "/", "text/html")
    if title not in index.decode() or fetch(origin, route, "text/html") != index:
        raise SystemExit(f"Wrong site or broken route at {origin}{route}")
    for suffix, types in [("js", ("application/javascript", "text/javascript")), ("css", ("text/css",))]:
        assets = re.findall(rf'(?:src|href)="(/assets/[^"]+\.{suffix})"', index.decode())
        if not assets:
            raise SystemExit(f"Missing {suffix} entry at {origin}")
        for path in assets:
            fetch(origin, path, *types)
    try:
        fetch(origin, "/assets/missing-smoke-test.js", "application/javascript", "text/javascript")
    except HTTPError as error:
        if error.code != 404:
            raise
    else:
        raise SystemExit("Missing asset returned a success status")
    for path in ["/gateway/user/hotel", "/gateway/user/roomType/list"]:
        result = json.loads(fetch(origin, path, "application/json"))
        if result.get("code") != 200 or not result.get("data"):
            raise SystemExit(f"Gateway failed at {origin}{path}")
    print(f"OK {origin} - {route}, JS, CSS, 404 and gateway")


if __name__ == "__main__":
    check_site(15173, "/rooms", "Qicheng Hotel")
    check_site(15174, "/cleaners", "运营工作台")
