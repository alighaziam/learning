import os
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[2]
model_dir = root / "tmp" / "lesson-voice" / "model"
g2p_dir = root / "tmp" / "lesson-voice" / "g2p"
os.environ["TV_FA_G2P_REVISION"] = "3f6994c82e52628fe948102a7009d281fc9aa99d"
os.environ["TV_FA_G2P_DEVICE"] = "cpu"
os.environ["HF_HUB_OFFLINE"] = "1"
sys.path.insert(0, str(model_dir / "code"))

import soundfile
from transformers import AutoTokenizer, T5ForConditionalGeneration
from tiny_voca import text as frontend
from tiny_voca.infer import load_model, speak_text

voice = os.environ.get("PROUZAL_SPEECH_VOICE", "fa_female")
if voice not in ("fa_male", "fa_female", "fa_child"):
    raise ValueError("Unsupported voice")
model = load_model(str(model_dir / "tiny-voca-persian.pt"))
tokenizer = AutoTokenizer.from_pretrained(str(g2p_dir), local_files_only=True)
g2p = T5ForConditionalGeneration.from_pretrained(str(g2p_dir), local_files_only=True).eval()
frontend._g2p = (tokenizer, g2p, "cpu")
speech, _ = speak_text(model, sys.stdin.buffer.read().decode("utf-8"), "fa_female" if voice == "fa_child" else voice, pitch_shift=3 if voice == "fa_child" else 0)
soundfile.write(os.environ["PROUZAL_SPEECH_FILE"], speech.numpy(), 24000)
