import json
import re
import sys


def plan_scenes(text):
    text = text.strip()
    if not text or len(text) > 3000:
        raise ValueError("Text must contain 1 to 3000 characters")
    sentences = re.split(r"(?<=[.!؟?؛])\s+|\n+", text)
    chunks = []
    current = ""
    for sentence in sentences:
        remaining = sentence.strip()
        while remaining:
            separator = "\n" if re.match(r"^(?:معلم|آموزگار|معلم مرد|معلم زن|دانش\s*آموز|دانش‌آموز|شاگرد|بچه|کودک|دختر|پسر|مادر|پدر|زن|مرد)\s*[:：]", remaining) else " "
            available = 220 - len(current) - bool(current)
            if available <= 0:
                chunks.append(current)
                current = ""
                continue
            if len(remaining) <= available:
                current += (separator if current else "") + remaining
                break
            split_at = remaining.rfind(" ", 0, available + 1)
            if split_at < 1:
                split_at = available
            current += (separator if current else "") + remaining[:split_at].strip()
            remaining = remaining[split_at:].strip()
            chunks.append(current)
            current = ""
    if current:
        chunks.append(current)
    if len(chunks) > 20:
        raise ValueError("Too many scenes")
    return [{"text": chunk, "seconds": max(3, min(120, round(len(chunk) / 10)))} for chunk in chunks]


def main():
    request = json.load(sys.stdin)
    json.dump({"scenes": plan_scenes(request["text"])}, sys.stdout, ensure_ascii=False)


if __name__ == "__main__":
    main()
