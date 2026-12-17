"""Bundle the guide for offline review. Requires fonttools[woff] and Three.js 0.160.1."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
THREE_SHA256 = "170c6789f43217c96b3170f4b42fafe135de7f7cd48497a4218f9757ee1d49fa"


def data(mime, path):
    return "data:" + mime + ";base64," + base64.b64encode(path.read_bytes()).decode()


def build(package, audio):
    html = (HERE / "guide-demo.html").read_text("utf8")
    js = (package / "build/three.min.js").read_bytes()
    if hashlib.sha256(js).hexdigest() != THREE_SHA256:
        raise ValueError("Expected three@0.160.1 from npm")
    license_text = (package / "LICENSE").read_text("utf8")
    script = "/*" + license_text + "*/\n" + js.decode().replace("</script>", r"<\/script>")
    avatar = (HERE / "guide-avatar.js").read_text("utf8")

    with TemporaryDirectory() as scratch:
        chars = Path(scratch) / "glyphs.txt"
        chars.write_text(html + "0123456789", encoding="utf8")

        def asset(match):
            path = (HERE / match[1]).resolve()
            if path.suffix == ".png":
                return data("image/png", path)
            out = Path(scratch) / (path.stem + ".woff2")
            subprocess.run([
                sys.executable, "-m", "fontTools.subset", str(path),
                "--text-file=" + str(chars), "--flavor=woff2", "--output-file=" + str(out)
            ], check=True)
            return data("font/woff2", out)

        html = re.sub(r'(\.\./\.\./\.\./apps/[^"]+\.(?:png|ttf))', asset, html)
    if audio:
        keys = re.findall(r'^ ([a-z]+):"', html, re.M)
        if not keys:
            raise ValueError("No voice cues found")
        sounds = {k: data("audio/mpeg", audio / (k + ".mp3")) for k in keys}
        html = html.replace("const clips={};", "const clips=" + json.dumps(sounds) + ";")
    html = html.replace('<script src="https://cdn.jsdelivr.net/npm/three@0.160.1/build/three.min.js"></script>',
                        "<script>" + script + "\n</script>")
    html = html.replace('<script src="./guide-avatar.js"></script>', "<script>\n" + avatar + "\n</script>")
    if "<script src=" in html or "../../../apps/" in html:
        raise ValueError("An external asset is still present")
    return html


if __name__ == "__main__":
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("three", type=Path, help="Extracted three@0.160.1 package root")
    args.add_argument("output", type=Path)
    args.add_argument("--audio", type=Path, help="Optional MP3 directory, one file per voice cue")
    config = args.parse_args()
    if config.output.resolve() == HERE / "guide-demo.html":
        args.error("Choose an output file other than the source")
    config.output.write_text(build(config.three, config.audio), encoding="utf8", newline="\n")
