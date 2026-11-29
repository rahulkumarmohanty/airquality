#!/usr/bin/env python3
"""Build the AeroNest hackathon demo video from the supplied source recording."""

from __future__ import annotations

import json
import shutil
import subprocess
import sys
from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path
from typing import NoReturn


BASE_DIR = Path(__file__).resolve().parent
INPUT_VIDEO = BASE_DIR / "WhatsApp Video 2026-11-27 at 4.22.19 PM.mp4"
OUTPUT_VIDEO = BASE_DIR / "aeronest_demo_final.mp4"
TEMP_DIR = BASE_DIR / "_tmp_clips"


@dataclass(frozen=True)
class Caption:
    start: float
    end: float
    text: str


@dataclass(frozen=True)
class Clip:
    name: str
    start: float
    end: float
    speed: float = 1.0
    captions: tuple[Caption, ...] = ()
    privacy_mask: bool = False


CLIPS = (
    Clip(
        "clip_01",
        120,
        124,
        captions=(Caption(0, 4, "1. AeroNest — Live Hyperlocal AQI & SmogCast"),),
    ),
    Clip(
        "clip_02",
        130,
        147,
        captions=(Caption(0, 4, "2. Live Profile Setup — Asthma & Two-Wheeler"),),
        privacy_mask=True,
    ),
    Clip(
        "clip_03",
        5,
        28,
        captions=(
            Caption(4, 8, "GenAI Daily Brief (Powered by Gemini)"),
            Caption(10, 15, "Live GenAI Q&A — Context-Aware Answer"),
        ),
    ),
    Clip(
        "clip_04",
        65,
        92,
        captions=(
            Caption(0, 4, "3. Multimodal GenAI — Live AI Room Scan"),
            Caption(9, 14, "Gemini Vision: AR Pins + Ranked PM2.5 Hacks"),
        ),
    ),
    Clip(
        "clip_05",
        30,
        46,
        captions=(Caption(0, 4.5, "4. BreathBudget — Live Micro-Plume (+35%)"),),
    ),
    Clip(
        "clip_06a",
        160,
        165,
        captions=(Caption(0, 4.5, "Dynamic Cap: 180 -> 120 ug/day (Asthma)"),),
    ),
    Clip("clip_06b", 165, 175, speed=1.5),
    Clip(
        "clip_06c",
        175,
        187,
        captions=(Caption(3, 7.5, "Activity Sim: Running Burns 32.8 ug/hr"),),
    ),
    Clip(
        "clip_06d",
        198,
        208,
        captions=(Caption(1, 6, "Calendar Shield: Rescheduled Run Saves 58 ug"),),
    ),
)


FONT_CANDIDATES = (
    Path("C:/Windows/Fonts/segoeuib.ttf"),
    Path("C:/Windows/Fonts/arialbd.ttf"),
    Path("/System/Library/Fonts/Supplemental/Arial Bold.ttf"),
    Path("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"),
    Path("/usr/share/fonts/truetype/liberation2/LiberationSans-Bold.ttf"),
    Path("/usr/share/fonts/truetype/msttcorefonts/Arial_Bold.ttf"),
)


def fail(message: str) -> NoReturn:
    print(f"Error: {message}", file=sys.stderr)
    raise SystemExit(1)


def run(command: list[str], *, capture_output: bool = False) -> subprocess.CompletedProcess[str]:
    try:
        return subprocess.run(
            command,
            check=True,
            text=True,
            capture_output=capture_output,
        )
    except subprocess.CalledProcessError as exc:
        if exc.stdout:
            print(exc.stdout, file=sys.stderr)
        if exc.stderr:
            print(exc.stderr, file=sys.stderr)
        fail(f"Command failed with exit status {exc.returncode}: {command[0]}")


def find_font() -> Path:
    for candidate in FONT_CANDIDATES:
        if candidate.is_file():
            return candidate

    import os

    if os.name == "nt":
        windows = Path(os.environ.get("WINDIR", "C:/Windows"))
        for name in ("segoeuib.ttf", "arialbd.ttf"):
            candidate = windows / "Fonts" / name
            if candidate.is_file():
                return candidate
    fail("Could not locate a bold sans-serif font for drawtext.")


def resolve_ffmpeg_tools() -> tuple[str, str]:
    ffmpeg = shutil.which("ffmpeg")
    ffprobe = shutil.which("ffprobe")
    if not ffmpeg or not ffprobe:
        missing = [name for name, path in (("ffmpeg", ffmpeg), ("ffprobe", ffprobe)) if not path]
        fail(f"Required executable(s) missing from PATH: {', '.join(missing)}")

    candidates = [(Path(ffmpeg), Path(ffprobe))]
    for prefix in (Path("/opt/homebrew/opt/ffmpeg-full/bin"), Path("/usr/local/opt/ffmpeg-full/bin")):
        candidates.append((prefix / "ffmpeg", prefix / "ffprobe"))

    checked: set[Path] = set()
    for binary, probe in candidates:
        if binary in checked or not binary.is_file() or not probe.is_file():
            continue
        checked.add(binary)
        filters = run([str(binary), "-hide_banner", "-filters"], capture_output=True).stdout
        if any(line.split()[1:2] == ["drawtext"] for line in filters.splitlines()):
            return str(binary), str(probe)
    fail("No available FFmpeg build includes the required drawtext filter.")


def filter_quote(value: str | Path) -> str:
    escaped = (
        str(value)
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace(":", "\\:")
        .replace(",", "\\,")
    )
    return f"'{escaped}'"


def probe_video(ffprobe: str) -> dict:
    result = run(
        [
            ffprobe,
            "-v",
            "error",
            "-show_entries",
            "format=duration,size:stream=codec_type,width,height,avg_frame_rate,r_frame_rate",
            "-of",
            "json",
            str(INPUT_VIDEO),
        ],
        capture_output=True,
    )
    data = json.loads(result.stdout)
    video_stream = next(
        (stream for stream in data.get("streams", []) if stream.get("codec_type") == "video"),
        None,
    )
    if video_stream is None:
        fail("The input file does not contain a video stream.")
    audio_present = any(
        stream.get("codec_type") == "audio" for stream in data.get("streams", [])
    )
    try:
        fps = Fraction(video_stream.get("avg_frame_rate", "0/0"))
        if fps <= 0:
            fps = Fraction(video_stream.get("r_frame_rate", "0/0"))
        if fps <= 0:
            raise ValueError("invalid frame rate")
        duration = float(data["format"]["duration"])
        width = int(video_stream["width"])
        height = int(video_stream["height"])
    except (KeyError, TypeError, ValueError, ZeroDivisionError) as exc:
        fail(f"Could not read required input video metadata: {exc}")

    return {
        "width": width,
        "height": height,
        "fps": fps,
        "duration": duration,
        "has_audio": audio_present,
    }


def make_filter(
    clip: Clip,
    width: int,
    height: int,
    fps: Fraction,
    font: Path,
) -> str:
    filters = ["setpts=PTS-STARTPTS"]
    if clip.speed != 1.0:
        filters.append(f"setpts=PTS/{clip.speed:g}")
    filters.extend((f"fps={float(fps):.6f}", "setsar=1"))

    if clip.privacy_mask:
        filters.append(
            "drawbox="
            f"x=0:y={int(height * 0.56)}:w={width}:h={int(height * 0.065)}:"
            "color=0x171B20:t=fill:enable='between(t,4,7.5)'"
        )

    font_size = int(width * 0.036)
    top = int(height * 0.055)
    for caption_index, caption in enumerate(clip.captions):
        text_file = TEMP_DIR / f"{clip.name}_caption_{caption_index}.txt"
        text_file.write_text(caption.text, encoding="utf-8")
        filters.append(
            "drawtext="
            f"fontfile={filter_quote(font)}:"
            f"textfile={filter_quote(text_file)}:"
            f"fontsize={font_size}:fontcolor=white:"
            "x=(w-text_w)/2:"
            f"y={top}:box=1:boxcolor=0x0E1114@0.85:boxborderw=18:"
            "expansion=none:"
            f"enable='between(t,{caption.start:g},{caption.end:g})'"
        )
    return ",".join(filters)


def main() -> None:
    ffmpeg, ffprobe = resolve_ffmpeg_tools()
    if not INPUT_VIDEO.is_file():
        fail(f"Input video not found: {INPUT_VIDEO}")
    if TEMP_DIR.exists():
        fail(f"Temporary folder already exists; move or remove it before running: {TEMP_DIR}")

    font = find_font()
    metadata = probe_video(ffprobe)
    if max(clip.end for clip in CLIPS) > metadata["duration"]:
        fail(
            f"Input duration ({metadata['duration']:.3f}s) is shorter than a requested clip."
        )

    print(
        f"Input: {metadata['width']}x{metadata['height']} at "
        f"{float(metadata['fps']):.3f} fps; audio: "
        f"{'yes' if metadata['has_audio'] else 'no'}"
    )
    TEMP_DIR.mkdir()
    concat_file = TEMP_DIR / "concat.txt"
    concat_entries = []
    for clip in CLIPS:
        output = TEMP_DIR / f"{clip.name}.mp4"
        duration = clip.end - clip.start
        command = [
            ffmpeg,
            "-hide_banner",
            "-loglevel",
            "error",
            "-y",
            "-ss",
            f"{clip.start:g}",
            "-t",
            f"{duration:g}",
            "-i",
            str(INPUT_VIDEO),
            "-vf",
            make_filter(
                clip,
                metadata["width"],
                metadata["height"],
                metadata["fps"],
                font,
            ),
            "-map",
            "0:v:0",
        ]
        if metadata["has_audio"]:
            command.extend(("-map", "0:a:0?"))
            if clip.speed != 1.0:
                command.extend(("-af", f"atempo={clip.speed:g}"))
            command.extend(("-c:a", "aac", "-b:a", "128k"))
        else:
            command.append("-an")
        command.extend(
            (
                "-c:v",
                "libx264",
                "-crf",
                "20",
                "-preset",
                "medium",
                "-pix_fmt",
                "yuv420p",
                "-r",
                f"{float(metadata['fps']):.6f}",
                "-movflags",
                "+faststart",
                str(output),
            )
        )
        print(f"Processing {clip.name} ({duration:g}s at {clip.speed:g}x)")
        run(command)
        concat_entries.append(f"file '{output.name}'")

    concat_file.write_text("\n".join(concat_entries) + "\n", encoding="utf-8")
    final_command = [
        ffmpeg,
        "-hide_banner",
        "-loglevel",
        "error",
        "-y",
        "-f",
        "concat",
        "-safe",
        "0",
        "-i",
        str(concat_file),
        "-c:v",
        "libx264",
        "-crf",
        "20",
        "-preset",
        "medium",
        "-pix_fmt",
        "yuv420p",
    ]
    if metadata["has_audio"]:
        final_command.extend(("-c:a", "aac", "-b:a", "128k"))
    else:
        final_command.append("-an")
    final_command.extend(("-movflags", "+faststart", str(OUTPUT_VIDEO)))
    run(final_command)

    final_info = json.loads(
        run(
            [
                ffprobe,
                "-v",
                "error",
                "-show_entries",
                "format=duration,size",
                "-of",
                "json",
                str(OUTPUT_VIDEO),
            ],
            capture_output=True,
        ).stdout
    )["format"]
    final_duration = float(final_info["duration"])
    if final_duration >= 240:
        fail(f"Final video is not under 4 minutes ({final_duration:.3f}s).")
    expected_duration = sum(
        (clip.end - clip.start) / clip.speed for clip in CLIPS
    )
    if abs(final_duration - expected_duration) > 1:
        fail(
            f"Final duration ({final_duration:.3f}s) differs from the planned "
            f"clip duration ({expected_duration:.3f}s)."
        )
    shutil.rmtree(TEMP_DIR)
    print(f"Created: {OUTPUT_VIDEO}")
    print(f"Duration: {final_duration:.2f} seconds")
    print(f"File size: {int(final_info['size']):,} bytes")


if __name__ == "__main__":
    main()
