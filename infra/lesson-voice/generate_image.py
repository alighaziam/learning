import json
import os
import re
import sys
from pathlib import Path


def build_prompt(text):
    words = []
    mappings = [
        (r"معلم|آموزگار", "a teacher"),
        (r"دانش.?آموز|کودک|بچه|پسر|دختر", "school children"),
        (r"سیب", "apples"),
        (r"جمع|تفریق|ضرب|تقسیم|عدد|ریاضی|تقریب", "learning mathematics in a classroom"),
        (r"گیاه|گل|درخت|طبیعت", "plants in a garden"),
        (r"آب|دریا|رود", "water and nature"),
        (r"کتاب|خواندن|داستان", "reading a book"),
        (r"فضا|ستاره|سیاره|خورشید", "stars and planets"),
    ]
    for pattern, description in mappings:
        if re.search(pattern, text):
            words.append(description)
    english = " ".join(re.findall(r"[A-Za-z][A-Za-z0-9 ,.'-]{1,180}", text))[:300].strip()
    if english:
        words.append(english)
    if not words:
        words.append("a teacher and children learning together in a classroom")
    return "children's educational storybook illustration, colorful, friendly, " + ", ".join(words) + ", no text, no watermark"


def main():
    import torch
    from diffusers import StableDiffusionPipeline

    request = json.load(sys.stdin)
    description = request["prompt"].strip()
    if not description or len(description) > 1000:
        raise ValueError("Invalid scene description")
    model = Path(__file__).resolve().parents[2] / "tmp/lesson-image/model"
    torch.set_num_threads(2)
    pipeline = StableDiffusionPipeline.from_pretrained(
        str(model), variant="fp16", torch_dtype=torch.float32,
        use_safetensors=True, local_files_only=True,
    ).to("cpu")
    pipeline.enable_attention_slicing()
    result = pipeline(build_prompt(description), height=256, width=256,
                      num_inference_steps=12, guidance_scale=7.5)
    if result.nsfw_content_detected and result.nsfw_content_detected[0]:
        raise ValueError("Image was rejected by the safety checker")
    result.images[0].save(os.environ["PROUZAL_IMAGE_FILE"], format="PNG")


if __name__ == "__main__":
    main()
