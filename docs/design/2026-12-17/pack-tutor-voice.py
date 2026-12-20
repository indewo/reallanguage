"""Pack approved Chinese prompt WAVs. No account, credentials or network required.

python pack-tutor-voice.py lines.json wav-directory [ffmpeg] [voice]
The source directory contains <voice>_<first 16 hex of SHA256(UTF-8 caption)>.wav.
The 2026-12-20 prompts use Serena. Pass Cherry to rebuild the previous version.
"""
from array import array
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import math
from pathlib import Path
import subprocess
import sys
import wave

assets = Path(__file__).resolve().parents[3] / 'apps/android/app/src/main/assets/tutor/voice'
ffmpeg = sys.argv[3] if len(sys.argv) > 3 else 'ffmpeg'
voice = sys.argv[4] if len(sys.argv) > 4 else 'Serena'


def pack(text):
    key = hashlib.sha256(text.encode()).hexdigest()[:16]
    source = Path(sys.argv[2]) / f'{voice}_{key}.wav'
    with wave.open(str(source)) as wav:
        if (wav.getnchannels(), wav.getsampwidth(), wav.getframerate()) != (1, 2, 24000):
            raise ValueError(f'Expected 24 kHz mono PCM: {key}')
        samples = array('h', wav.readframes(wav.getnframes()))
        if sys.byteorder == 'big':
            samples.byteswap()
    # One 40 ms window per jaw position. Ignore the noise floor and use the
    # 95th percentile so a plosive does not flatten the rest of the sentence.
    frames = [samples[i:i+960] for i in range(0, len(samples), 960)]
    rms = [math.sqrt(sum(x*x for x in frame)/len(frame)) for frame in frames]
    reference = sorted(rms)[int(len(rms)*.95)]
    if reference < 100 or not 10 <= len(frames) <= 375 or '\t' in text or '\n' in text:
        raise ValueError(f'Check voice source: {key}')
    levels = ''.join(str(min(6, round(6*(v/reference)**.65))) if v > reference*.045 else '0' for v in rms)
    gain = min(5600/reference, 29000/max(map(abs, samples)))
    subprocess.run([ffmpeg, '-nostdin', '-v', 'error', '-y', '-i', str(source),
                    '-map_metadata', '-1', '-af', f'volume={gain:.5f}', '-c:a', 'libopus',
                    '-b:a', '36k', '-vbr', 'on', str(assets / f'{key}.ogg')], check=True)
    return f'{key}\t{text}\t{levels}\n'


if __name__ == '__main__':
    assets.mkdir(exist_ok=True, parents=True)
    lines = json.loads(Path(sys.argv[1]).read_text(encoding='utf-8-sig'))
    with ThreadPoolExecutor(max_workers=3) as pool:
        rows = list(pool.map(pack, sorted(set(lines))))
    (assets / 'index.tsv').write_bytes(''.join(rows).encode())
    print(f'{len(rows)} lines')
