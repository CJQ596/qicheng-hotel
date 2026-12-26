"""Run inside the Ubuntu VM. Do not print authentication data."""
import argparse
import json
from pathlib import Path
from urllib.parse import urlencode
from urllib.request import Request, build_opener, ProxyHandler


BASE = "http://127.0.0.1:18080"
client = build_opener(ProxyHandler({}))


def request(path, form=None, token=None):
    headers = {"Authorization": f"Bearer {token}"} if token else {}
    data = urlencode(form).encode() if form is not None else None
    with client.open(Request(BASE + path, data, headers), timeout=10) as response:
        result = json.load(response)
    if result.get("code") != 200:
        raise SystemExit(f"{path} failed, business code {result.get('code')}")
    return result.get("data")


def check_session():
    settings = Path(__file__).parent / ".private/server.env"
    code = next(line.split("=", 1)[1] for line in settings.read_text().splitlines()
                if line.startswith("APP_AUTH_DEMO_CODE="))
    login = request("/api/user/login", {"phone": "13800006501", "code": code})
    token = login["accessToken"]
    try:
        refreshed = request("/api/token/refresh", {"refreshToken": login["refreshToken"]})
        token = refreshed["accessToken"]
        if refreshed["user"]["id"] != login["user"]["id"]:
            raise SystemExit("Session identity mismatch")
    finally:
        request("/api/logout", {}, token)
    print("Session OK - demo guest login, Redis token rotation and logout")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--session", action="store_true", help="Create or reuse a VM demo guest")
    args = parser.parse_args()
    request("/user/hotel")
    rooms = request("/user/roomType/list")
    if not isinstance(rooms, list) or not rooms:
        raise SystemExit("No room types in the demo database")
    print(f"Server OK - hotel API and {len(rooms)} room types")
    if args.session:
        check_session()
