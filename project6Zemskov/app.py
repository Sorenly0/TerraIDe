"""Локальное приложение для классификации хлебобулочных изделий."""
import argparse
import base64
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
import json
from pathlib import Path
from urllib.parse import urlsplit

from PIL import Image
from classifier import Classifier, MAX_BYTES, ROOT, decode_image

WEB = ROOT / "web"
BUILD_ID = "original-head-reference-refinement-2026-12-13-v11"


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
            photo, fmt = decode_image(self.rfile.read(length))
            result = self.server.classifier.predict(photo)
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
        print(f"Определитель выпечки [{BUILD_ID}] — http://{args.host}:{args.port}/", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            print("\nСервер остановлен.", flush=True)


if __name__ == "__main__":
    main()
