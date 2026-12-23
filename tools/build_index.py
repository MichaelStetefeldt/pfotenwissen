#!/usr/bin/env python3
"""Updates content/index.json from the pack files in content/packs/.

For every pack the script fills in id, topic, title, description, version, sha256, size and the
number of questions and game items. Settings that only live in the index (e.g. "bundled") are kept.

    python3 tools/build_index.py          # update content/index.json
    python3 tools/build_index.py --check  # only check (exit code 1 if the index is outdated), used in CI

The app checks sha256 and size on download, so the index must be rebuilt after every pack change.
A pack whose content changed needs a higher "version" - otherwise installed apps never get the change.
"""
from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
CONTENT = ROOT / "content"
INDEX = CONTENT / "index.json"
PACKS = CONTENT / "packs"
GAME_KINDS = ("truefalse", "pairs", "categorize", "sequences", "scenarios")
PACK_ID = re.compile(r"^[a-z0-9][a-z0-9-]{1,63}$")  # same rule as the app (PackValidator)


def load_json(path: pathlib.Path):
    with path.open(encoding="utf-8") as f:
        return json.load(f)


def entry_for(path: pathlib.Path, previous: dict | None) -> dict:
    raw = path.read_bytes()
    pack = json.loads(raw.decode("utf-8"))
    if not PACK_ID.match(pack["id"]):
        raise SystemExit(f"{path.name}: ungültige Paket-ID '{pack['id']}' (erlaubt: a-z, 0-9, Bindestrich).")
    # The app recognises its bundled packs by file name, so the name must be the pack id.
    if path.name != f"{pack['id']}.json":
        raise SystemExit(f"{path.name}: Die Datei muss '{pack['id']}.json' heißen (wie die Paket-ID).")
    games = pack.get("games", {})
    entry = {
        "id": pack["id"],
        "topic": pack["topic"]["id"],
        "title": pack["title"],
        "description": pack.get("description", ""),
        "version": pack["version"],
        "file": f"packs/{path.name}",
        "sha256": hashlib.sha256(raw).hexdigest(),
        "size": len(raw),
        "questions": len(pack.get("questions", [])),
        "gameItems": sum(len(games.get(k, [])) for k in GAME_KINDS),
        "articles": len(pack.get("articles", [])),
        "format": pack.get("format", 1),
        "bundled": bool(previous.get("bundled", False)) if previous else False,
    }
    if previous and previous.get("version", 0) > entry["version"]:
        raise SystemExit(f"{path.name}: version {entry['version']} ist niedriger als im Index ({previous['version']}).")
    if previous and previous.get("version") == entry["version"] and previous.get("sha256") not in (None, entry["sha256"]):
        raise SystemExit(
            f"{path.name}: Inhalt geändert, aber 'version' nicht erhöht (weiterhin {entry['version']}). "
            "Installierte Apps würden die Änderung nie bekommen – bitte 'version' im Paket um 1 erhöhen."
        )
    return entry


def build(index: dict) -> dict:
    previous = {e["id"]: e for e in index.get("packs", [])}
    files = sorted(PACKS.glob("*.json"))
    entries = []
    seen = set()
    for path in files:
        pack_id = load_json(path)["id"]
        if pack_id in seen:
            raise SystemExit(f"Pack id {pack_id} appears twice.")
        seen.add(pack_id)
        entries.append(entry_for(path, previous.get(pack_id)))
    # Keep the order of the existing index, new packs at the end.
    order = {pid: i for i, pid in enumerate(previous)}
    entries.sort(key=lambda e: order.get(e["id"], len(order)))
    for gone in sorted(set(previous) - seen):
        print(f"Hinweis: Paket '{gone}' hat keine Datei mehr und wird aus dem Index entfernt.", file=sys.stderr)
    result = {
        "format": index.get("format", 1),
        "name": index.get("name", "Pfotenwissen"),
        "updated": index.get("updated"),
        "packs": entries,
    }
    if result["packs"] != index.get("packs"):
        result["updated"] = datetime.date.today().isoformat()
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--check", action="store_true", help="do not write; fail if the index is outdated")
    args = parser.parse_args()

    index = load_json(INDEX) if INDEX.exists() else {"format": 1, "name": "Pfotenwissen", "packs": []}
    result = build(index)
    if args.check:
        if result["packs"] != index.get("packs"):
            print("content/index.json ist veraltet. Bitte 'python3 tools/build_index.py' ausführen.", file=sys.stderr)
            return 1
        print(f"Index aktuell: {len(result['packs'])} Pakete.")
        return 0
    INDEX.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    for e in result["packs"]:
        flag = "mitgeliefert" if e["bundled"] else "online"
        print(f"{e['id']} v{e['version']}: {e['questions']} Fragen, {e['gameItems']} Spielinhalte, {e['size']} Bytes ({flag})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
