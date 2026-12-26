"""Compile all pure-Java test sources once, then run the suite on Windows or Linux."""
from pathlib import Path
import subprocess, shlex
root=Path(__file__).resolve().parents[1]
out=root/"build"/"core-tests"
out.mkdir(parents=True,exist_ok=True)
commands=[]
sources=set()
for line in (root/"RUN_CORE_TESTS.bat").read_text(encoding="utf-8").splitlines():
    line=line.strip()
    if not line.startswith(("java ","javac ")): continue
    line=line.replace("%SRC%","src/main/java/ru/gravityforest/terrainmorph").replace("\\","/")
    cmd=[str(out) if arg==".build-tests" else arg for arg in shlex.split(line)]
    if cmd[0]=="javac": sources.update(arg for arg in cmd if arg.endswith(".java"))
    else: commands.append(cmd)
subprocess.run(["javac","--release","25","-encoding","UTF-8","-d",str(out),*sorted(sources)],cwd=root,check=True)
for cmd in commands:
    subprocess.run(cmd,cwd=root,check=True)
print(f"Core suite passed: {len(commands)} Java test invocations",flush=True)
