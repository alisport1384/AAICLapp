#!/usr/bin/env python3
"""Materialises app/src/main/assets/web/config.json from the MODEL_CONFIG secret.

The secret is base64 encoded JSON (the workflow keeps it opaque so no key ever
lands in the repository in clear text). Two shapes are accepted:

  1) {"format": "aaiicl-config-1", "models": [{"label","origin","path","key"}, ...]}
  2) the legacy single-service array [{"url": "https://host/chat", "key": "..."}, ...]
     which is upgraded to the three-model shape in order.
"""
import base64
import binascii
import json
import os
import sys

OUT_PATH = os.path.join("app", "src", "main", "assets", "web", "config.json")


def fail(message):
    print("inject_config: " + message, file=sys.stderr)
    sys.exit(1)


def decode_secret(raw):
    raw = raw.strip()
    if raw.startswith("{") or raw.startswith("["):
        return raw
    try:
        return base64.b64decode(raw).decode("utf-8")
    except (binascii.Error, UnicodeDecodeError):
        return raw


def to_models(document):
    models = []
    if isinstance(document, dict) and isinstance(document.get("models"), list):
        for entry in document["models"]:
            if not isinstance(entry, dict):
                continue
            models.append({
                "label": str(entry.get("label") or (len(models) + 1)),
                "origin": str(entry.get("origin") or "").rstrip("/"),
                "path": str(entry.get("path") or ""),
                "key": str(entry.get("key") or ""),
            })
    elif isinstance(document, list):
        for entry in document:
            if not isinstance(entry, dict):
                continue
            url = str(entry.get("url") or entry.get("origin") or "")
            path = str(entry.get("path") or "")
            if url and not path:
                if "://" in url:
                    _, rest = url.split("://", 1)
                    if "/" in rest:
                        host, tail = rest.split("/", 1)
                        url = "https://" + host
                        path = "/" + tail
            models.append({
                "label": str(len(models) + 1),
                "origin": url.rstrip("/"),
                "path": path,
                "key": str(entry.get("key") or ""),
            })
    return [m for m in models if m["origin"].startswith("https://") and m["path"] and m["key"]]


def main():
    secret = os.environ.get("MODEL_CONFIG", "")
    if not secret.strip():
        fail("MODEL_CONFIG is missing; refusing to build an unconfigured APK.")
    text = decode_secret(secret)
    try:
        document = json.loads(text)
    except json.JSONDecodeError as error:
        fail("MODEL_CONFIG is not valid JSON: %s" % error)
    models = to_models(document)
    if not models:
        fail("MODEL_CONFIG does not contain any usable https model entry.")
    for model in models:
        if not model["path"].startswith("/"):
            model["path"] = "/" + model["path"]
    payload = {"format": "aaiicl-config-1", "models": models}
    os.makedirs(os.path.dirname(OUT_PATH), exist_ok=True)
    with open(OUT_PATH, "w", encoding="utf-8") as handle:
        json.dump(payload, handle, ensure_ascii=False, indent=2)
    print("inject_config: wrote %d model entries to %s" % (len(models), OUT_PATH))
    for index, model in enumerate(models, start=1):
        print("  model %d -> %s%s" % (index, model["origin"], model["path"]))


if __name__ == "__main__":
    main()
