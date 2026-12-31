import argparse
import math
import re
import shutil
import subprocess
import tempfile
import textwrap
from pathlib import Path

from plan_scenes import plan_scenes


def explicit_addition(text):
    numbers = {"صفر": "0", "یک": "1", "دو": "2", "سه": "3", "چهار": "4", "پنج": "5", "شش": "6", "هفت": "7", "هشت": "8", "نه": "9", "ده": "10"}
    number = "|".join(numbers)
    match = re.search(rf"({number})\s*(?:به\s+علاوه|\+)\s*({number})\s*(?:برابر(?:\s+با)?|مساوی(?:\s+با)?|=)\s*({number})", text)
    if not match:
        return None
    return " + ".join(numbers[value] for value in match.groups()[:2]) + " = " + numbers[match.group(3)]


def duration_of(path):
    result = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "default=noprint_wrappers=1:nokey=1", str(path)],
        check=True, capture_output=True, text=True,
    )
    duration = float(result.stdout.strip())
    if not math.isfinite(duration) or duration <= 0 or duration > 300:
        raise ValueError("Audio must be between zero and five minutes")
    return duration


def ass_time(seconds):
    centiseconds = max(0, round(seconds * 100))
    hours, remainder = divmod(centiseconds, 360000)
    minutes, remainder = divmod(remainder, 6000)
    whole_seconds, fraction = divmod(remainder, 100)
    return f"{hours}:{minutes:02}:{whole_seconds:02}.{fraction:02}"


def typed_captions(scenes, duration):
    header = """[Script Info]
ScriptType: v4.00+
PlayResX: 720
PlayResY: 1280
WrapStyle: 2

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Caption,Tahoma,28,&H00FFFFFF,&H00FFFFFF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,0,0,9,65,65,900,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
    events = []
    elapsed = 0.0
    total_weight = sum(len(scene["text"]) for scene in scenes)
    for scene in scenes:
        start = elapsed
        elapsed += duration * len(scene["text"]) / total_weight
        text = scene["text"].replace("\\", "＼").replace("{", "｛").replace("}", "｝")
        lines = textwrap.wrap(text, width=36, break_long_words=False)
        character_count = sum(len(line) for line in lines)
        typing_end = start + (elapsed - start) * .85
        for count in range(1, character_count + 1):
            remaining = count
            visible_lines = []
            for line in lines:
                if remaining <= 0:
                    break
                visible_lines.append(line[:remaining])
                remaining -= len(line)
            visible = "\\N".join(visible_lines)
            event_start = start + (typing_end - start) * (count - 1) / character_count
            event_end = start + (typing_end - start) * count / character_count
            if count == character_count:
                event_end = elapsed
            events.append(f"Dialogue: 0,{ass_time(event_start)},{ass_time(event_end)},Caption,,0,0,0,,{visible}")
    return header + "\n".join(events) + "\n"


def render(text, audio, output, font):
    scenes = plan_scenes(text)
    duration = duration_of(audio)
    total_weight = sum(len(scene["text"]) for scene in scenes)
    with tempfile.TemporaryDirectory(prefix="lesson-render-") as temporary:
        work = Path(temporary)
        asset_directory = Path(__file__).resolve().parents[2] / "frontend/prouzal-web/src/assets/lesson-studio"
        classroom = asset_directory / "classroom.png"
        addition = asset_directory / "math-story.png"
        has_art = classroom.exists() and addition.exists()
        shutil.copyfile(font, work / "font.ttf")
        (work / "captions.ass").write_text(typed_captions(scenes, duration), encoding="utf-8")
        filters = ["drawbox=x=32:y=50:w=656:h=130:color=0x123251:t=fill",
                   "drawbox=x=32:y=210:w=656:h=620:color=0xe3f5fc:t=fill",
                   "drawbox=x=32:y=860:w=656:h=330:color=0x123251:t=fill"]
        elapsed = 0.0
        for index, scene in enumerate(scenes):
            start = elapsed
            elapsed += duration * len(scene["text"]) / total_weight
            (work / f"title{index}.txt").write_text(f"صحنه {index + 1}", encoding="utf-8")
            condition = f"between(t,{start:.4f},{elapsed:.4f})"
            filters.append(f"drawtext=fontfile=font.ttf:textfile=title{index}.txt:expansion=none:fontcolor=white:fontsize=36:x=w-text_w-65:y=95:text_shaping=1:enable='{condition}'")
            if not has_art and any(word in scene["text"] for word in ("عدد", "جمع", "ریاضی", "تفریق", "ضرب", "تقسیم")):
                (work / f"visual{index}.txt").write_text("ریاضی", encoding="utf-8")
                filters.append(f"drawtext=fontfile=font.ttf:textfile=visual{index}.txt:fontcolor=0x284d78:fontsize=52:x=(w-text_w)/2:y=315:text_shaping=1:enable='{condition}'")
                equation = explicit_addition(scene["text"])
                if equation:
                    (work / f"equation{index}.txt").write_text(equation, encoding="utf-8")
                    filters.append(f"drawbox=x=105:y=420:w=510:h=140:color=0xffffff:t=fill:enable='{condition}'")
                    filters.append(f"drawtext=fontfile=font.ttf:textfile=equation{index}.txt:fontcolor=0x284d78:fontsize=70:x=(w-text_w)/2:y=450:text_shaping=0:enable='{condition}'")
        filters.append("ass=filename=captions.ass")
        math_periods = []
        elapsed = 0.0
        for scene in scenes:
            start = elapsed
            elapsed += duration * len(scene["text"]) / total_weight
            if any(word in scene["text"] for word in ("عدد", "جمع", "ریاضی", "تفریق", "ضرب", "تقسیم")):
                math_periods.append((start, elapsed, bool(explicit_addition(scene["text"]))))
        if math_periods and classroom.exists() and addition.exists():
            classroom_labels = "".join(f"[classroom{index}]" for index in range(len(math_periods)))
            addition_count = sum(1 for _, _, is_addition in math_periods if is_addition)
            graph_parts = [f"[1:v]scale=656:620:force_original_aspect_ratio=increase,crop=656:620,split={len(math_periods)}{classroom_labels}", f"[0:v]{','.join(filters[:3])}[base0]"]
            if addition_count:
                addition_labels = "".join(f"[addition{index}]" for index in range(addition_count))
                graph_parts.append(f"[2:v]scale=656:620:force_original_aspect_ratio=increase,crop=656:620,split={addition_count}{addition_labels}")
            else:
                graph_parts.append("[2:v]nullsink")
            current = "base0"
            addition_index = 0
            for index, (start, end, is_addition) in enumerate(math_periods):
                split = start + (end - start) * .5
                next_label = f"base{index + 1}a"
                graph_parts.append(f"[{current}][classroom{index}]overlay=32:210:enable='between(t,{start:.4f},{split if is_addition else end:.4f})'[{next_label}]")
                current = next_label
                if is_addition:
                    next_label = f"base{index + 1}b"
                    graph_parts.append(f"[{current}][addition{addition_index}]overlay=32:210:enable='between(t,{split:.4f},{end:.4f})'[{next_label}]")
                    current = next_label
                    addition_index += 1
            graph_parts.append(f"[{current}]{','.join(filters[3:])}[out]")
            graph = ";".join(graph_parts)
            inputs = ["-loop", "1", "-framerate", "24", "-i", str(classroom), "-loop", "1", "-framerate", "24", "-i", str(addition)]
            video_filter = ["-filter_complex", graph, "-map", "[out]", "-map", "3:a:0"]
        else:
            inputs = []
            video_filter = ["-vf", ",".join(filters)]
        subprocess.run([
            "ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "color=c=0x183d5b:s=720x1280:r=24",
            *inputs, "-i", str(Path(audio).resolve()), *video_filter, "-t", str(duration), "-c:v", "libx264", "-preset", "veryfast",
            "-threads", "2", "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart", str(Path(output).resolve()),
        ], cwd=work, check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Render a simple educational MP4 from Persian text and audio.")
    parser.add_argument("--text-file", required=True)
    parser.add_argument("--audio", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--font", default="C:/Windows/Fonts/tahoma.ttf")
    arguments = parser.parse_args()
    render(Path(arguments.text_file).read_text(encoding="utf-8"), arguments.audio, arguments.output, arguments.font)
