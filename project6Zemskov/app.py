"""Локальное приложение для классификации хлебобулочных изделий."""
import argparse
import base64
import hashlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
import json
from pathlib import Path
from urllib.parse import urlsplit, parse_qs

from PIL import Image
from classifier import CLASSES, Classifier, MAX_BYTES, ROOT, decode_image, CHECKPOINTS

WEB = ROOT / "web"
BUILD_ID = "bakery-app-v19"


class Handler(BaseHTTPRequestHandler):
    def send_data(self, code, body, content_type):
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0")
        self.send_header("Pragma", "no-cache")
        self.send_header("Expires", "0")
        self.send_header("X-Classifier-Version", BUILD_ID)
        self.end_headers()
        self.wfile.write(body)

    def send_json(self, code, value):
        body = json.dumps(value, ensure_ascii=False).encode("utf-8")
        self.send_data(code, body, "application/json; charset=utf-8")

    def do_GET(self):
        path = urlsplit(self.path).path
        routes = {
            "/": ("index.html", "text/html; charset=utf-8"),
            "/style.css": ("style.css", "text/css; charset=utf-8"),
            "/app.js": ("app.js", "text/javascript; charset=utf-8"),
        }
        if path in routes:
            name, mime = routes[path]
            return self.send_data(200, (WEB / name).read_bytes(), mime)
        if path == "/api/model":
            report = json.loads((ROOT / "models/reports/evaluation.json").read_text(encoding="utf-8"))
            fit = report.get("fit", {})
            candidate = report.get("candidate", {})
            def metrics(group, key):
                data = group.get(key, {})
                return {k: data.get(k) for k in ("test", "top1", "top3") }
            modes = {}
            for key, name in CHECKPOINTS.items():
                modes[key] = {"name": name,
                              "test": metrics(candidate.get("checkpoints", {}), key),
                              "fresh": metrics(candidate.get("fresh", {}), key)}
            coverage_path = ROOT / "dataset/coverage.json"
            coverage = json.loads(coverage_path.read_text(encoding="utf-8")) if coverage_path.exists() else {}
            catalog_path = ROOT / "models/reports/catalog_check.json"
            catalog = json.loads(catalog_path.read_text(encoding="utf-8")) if catalog_path.exists() else {}
            if (catalog.get("weights") != self.server.active_weights_sha or catalog.get("app_version") != BUILD_ID
                    or catalog.get("references_sha256") != self.server.reference_sha):
                catalog = {}
            latest_path = ROOT / "models/reports/finetune_evaluation.json"
            latest = json.loads(latest_path.read_text(encoding="utf-8")) if latest_path.exists() else {}
            latest_test = latest.get("candidate", {}).get("fresh", {}).get("trained", {})
            return self.send_json(200, {
                "class_names": {item["id"]: item["name"] for item in CLASSES},
                "coverage": coverage, "catalog_summary": catalog.get("summary"),
                "active_weights_sha": self.server.active_weights_sha,
                "last_attempt": {"promoted": latest.get("promoted"), "training": latest.get("training_images"), "top1": latest_test.get("top1"), "test": latest_test.get("test")},
                "encoder": report.get("encoder", "MobileCLIP-S2"),
                "features": report.get("features", 512),
                "image_size": report.get("image_size", 256),
                "classes": 24, "version": BUILD_ID, "modes": modes,
                "fit": {k: fit.get(k) for k in ("epochs", "optimization", "loss", "validation", "validation_fit", "training", "validation_choice", "verified_training", "weak_training", "linked_photos")},
                "recipe_features": report.get("recipe_features"),
                "training_rows": report.get("training_rows"),
                "evaluation_kind": report.get("evaluation_kind", "") if report.get("app_version") == BUILD_ID and report.get("references_sha256") == self.server.reference_sha and report.get("active_head_sha256") == self.server.active_weights_sha else ""
            })
        if path == "/api/version":
            return self.send_json(200, {"version": BUILD_ID})
        if path == "/favicon.ico":
            return self.send_data(204, b"", "image/x-icon")
        self.send_error(404)

    def do_POST(self):
        if urlsplit(self.path).path != "/api/predict":
            return self.send_error(404)
        try:
            length = int(self.headers.get("Content-Length", 0))
            if length <= 0 or length > MAX_BYTES:
                return self.send_json(413, {
                    "error": "Выберите непустое изображение размером до 20 МБ."
                })
            checkpoint = parse_qs(urlsplit(self.path).query).get("checkpoint", ["trained"])[0]
            if checkpoint not in CHECKPOINTS:
                raise ValueError("Неизвестный чекпоинт.")
            photo, fmt = decode_image(self.rfile.read(length))
            result = self.server.classifier.predict(photo, checkpoint)
            if result["status"] != "known":
                result.update(ranking=[], similar_pair=False, review_pair=None, label_text=None)
            result.update(format=fmt, width=photo.width, height=photo.height, classifier_version=BUILD_ID)
            photo.thumbnail((920, 680), Image.Resampling.LANCZOS)
            preview = BytesIO()
            photo.save(preview, format="JPEG", quality=86)
            result["preview"] = (
                "data:image/jpeg;base64,"
                + base64.b64encode(preview.getvalue()).decode("ascii")
            )
            self.send_json(200, result)
        except ValueError as exc:
            self.send_json(400, {"error": str(exc)})
        except Exception:
            self.send_json(500, {
                "error": "Не удалось выполнить распознавание. Проверьте файлы модели."
            })


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=3000)
    args = parser.parse_args()

    model = Classifier()
    with ThreadingHTTPServer((args.host, args.port), Handler) as server:
        server.classifier = model
        server.reference_sha = hashlib.sha256((ROOT / "models/shared/outside_references.npz").read_bytes()).hexdigest()
        server.active_weights_sha = hashlib.sha256((ROOT / "models/03_trained/weights.npz").read_bytes()).hexdigest()
        print(f"Определитель выпечки [{BUILD_ID}] — http://{args.host}:{args.port}/", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            print("\nСервер остановлен.", flush=True)


if __name__ == "__main__":
    main()
