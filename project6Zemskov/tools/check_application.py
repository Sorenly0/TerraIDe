import json
import subprocess
import sys
import time
from pathlib import Path
from io import BytesIO
from urllib.request import Request,urlopen
from urllib.error import HTTPError,URLError
from PIL import Image

ROOT=Path(__file__).resolve().parents[1]
URL="http://127.0.0.1:39123"

def get(path,body=None):
    req=Request(URL+path,data=body)
    try:
        with urlopen(req,timeout=60) as res:return res.status,res.read()
    except HTTPError as exc:return exc.code,exc.read()

def main():
    report={}
    with subprocess.Popen([sys.executable,"app.py","--port","39123"],cwd=ROOT) as server:
        try:
            for _ in range(90):
                try:
                    code,data=get("/api/model")
                    if code==200:break
                except (URLError,TimeoutError):pass
                if server.poll() is not None:raise RuntimeError("Server exited")
                time.sleep(1)
            else:raise RuntimeError("Server did not start")
            model=json.loads(data)
            assert len(model["modes"])==3 and model["classes"]==24
            assert json.loads(get("/api/version")[1])["version"] == model["version"]
            coverage = model["coverage"]
            details = coverage["classes"]
            assert set(details) == set(model["class_names"]) and len(details) == 24
            assert coverage["target"] == 50
            assert coverage["linked"] + coverage["bundled"] == coverage["total"]
            assert all(c["photos"] == c["linked"] + c["bundled"] for c in details.values())
            assert coverage["total"] == sum(c["photos"] for c in details.values())
            assert coverage["missing"] == sum(max(0, 50 - c["photos"]) for c in details.values())
            assert coverage["complete"] == sum(c["photos"] >= 50 for c in details.values())
            assert get("/")[0]==200 and get("/app.js")[0]==200 and get("/style.css")[0]==200
            rows=json.loads((ROOT/"dataset/manifest.json").read_text(encoding="utf-8"))
            row=next(r for r in rows if r["split"]=="new_test" and r.get("image"))
            with Image.open(ROOT/row["image"]) as p:photo=p.convert("RGB")
            checks=[]
            for fmt in ("JPEG","PNG","WEBP"):
                buf=BytesIO();photo.save(buf,fmt)
                for mode in ("trained","adapted","text"):
                    code,data=get("/api/predict?checkpoint="+mode,buf.getvalue())
                    assert code==200,(mode,fmt,code,data[:200])
                    result=json.loads(data)
                    assert result["checkpoint"]==mode
                    if result["status"]=="known":
                        assert len(result["ranking"])==24
                        assert abs(sum(r["percent"] for r in result["ranking"])+result["outside"]-100)<.3
                    else:
                        assert result["ranking"]==[] and result["label_text"] is None
                    checks.append({"format":fmt,"mode":mode,"status":result["status"]})
            controls = sorted((ROOT / "dataset/apple_tests").glob("*.jpg"))
            assert len(controls) >= 5
            for apple in controls:
                variants = {"JPEG": apple.read_bytes()}
                with Image.open(apple) as original:
                    for fmt in ("PNG", "WEBP"):
                        encoded = BytesIO()
                        original.convert("RGB").save(encoded, fmt)
                        variants[fmt] = encoded.getvalue()
                for fmt, payload in variants.items():
                    for mode in ("trained", "adapted", "text"):
                        code, data = get("/api/predict?checkpoint=" + mode, payload)
                        assert code == 200
                        result = json.loads(data)
                        assert result["status"] == "outside" and result["ranking"] == [], (apple, mode, fmt)
                        assert result["review_pair"] is None and result["label_text"] is None
                        checks.append({"image":apple.name,"format":fmt,"mode":mode,"status":result["status"]})
            assert get("/api/predict?checkpoint=invalid",buf.getvalue())[0]==400
            assert get("/api/predict",b"not an image")[0]==400
            assert get("/api/predict",b"")[0]==413
            report={"checks":checks,"invalid_files":"passed","invalid_checkpoint":"passed","static_assets":"passed","model_metadata":"passed"}
        finally:
            server.terminate()
            server.wait(timeout=20)
    (ROOT/"models/reports/application_check.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
if __name__=="__main__":
    main()
