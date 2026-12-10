"""Локальное приложение. python app.py --port 3000"""
import argparse
import base64
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
import json
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

from PIL import Image
from classifier import CHECKPOINTS, CLASSES, Classifier, MAX_BYTES, ROOT, decode_image

WEB = ROOT / "web"


class Handler(BaseHTTPRequestHandler):
    def send_data(self, code, body, content_type):
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(body)

    def send_json(self, code, value):
        self.send_data(code, json.dumps(value, ensure_ascii=False).encode(), "application/json; charset=utf-8")

    def do_GET(self):
        path = urlsplit(self.path).path
        if path == "/api/catalog":
            return self.send_json(200, self.server.catalog)
        routes = {"/": ("index.html", "text/html; charset=utf-8"),
                  "/style.css": ("style.css", "text/css"), "/app.js": ("app.js", "text/javascript")}
        if path in routes:
            name, mime = routes[path]
            return self.send_data(200, (WEB / name).read_bytes(), mime)
        if path in self.server.photos:
            return self.send_data(200, self.server.photos[path].read_bytes(), "image/jpeg")
        self.send_error(404)

    def do_POST(self):
        query = urlsplit(self.path)
        if query.path != "/api/predict":
            return self.send_error(404)
        try:
            length = int(self.headers.get("Content-Length", 0))
            if length <= 0 or length > MAX_BYTES:
                return self.send_json(413, {"error": "Выберите непустое изображение размером до 20 МБ."})
            checkpoint = parse_qs(query.query).get("checkpoint", ["trained"])[0]
            photo, fmt = decode_image(self.rfile.read(length))
            result = self.server.classifier.predict(photo, checkpoint)
            result.update(format=fmt, width=photo.width, height=photo.height)
            photo.thumbnail((920, 680), Image.Resampling.LANCZOS)
            preview = BytesIO()
            photo.save(preview, format="JPEG", quality=86)
            result["preview"] = "data:image/jpeg;base64," + base64.b64encode(preview.getvalue()).decode()
            self.send_json(200, result)
        except ValueError as exc:
            self.send_json(400, {"error": str(exc)})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=3000)
    args = parser.parse_args()
    model = Classifier()
    assets = json.loads((WEB / "assets.json").read_text(encoding="utf-8"))
    metrics = json.loads((ROOT / "models" / "evaluation.json").read_text(encoding="utf-8"))
    with ThreadingHTTPServer((args.host, args.port), Handler) as server:
        server.classifier = model
        server.photos = {"/" + name: ROOT / name for name in assets["photos"]}
        server.catalog = dict(classes=[{k: row[k] for k in ("id", "name", "group", "description")} for row in CLASSES],
                              checkpoints=CHECKPOINTS, metrics=metrics, assets=assets)
        print(f"Мякиш — http://{args.host}:{args.port}/", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()
