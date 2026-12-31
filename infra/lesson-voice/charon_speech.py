import os
import re
import sys
import wave

from google import genai
from google.genai import types


def main():
    text = sys.stdin.buffer.read().decode("utf-8").strip()
    if not text or len(text) > 3000:
        raise ValueError("Invalid speech text")
    client = genai.Client(api_key=os.environ["GEMINI_API_KEY"])
    response = client.models.generate_content(
        model=os.environ.get("PROUZAL_CHARON_MODEL", "gemini-3.8-flash-tts"),
        contents=text,
        config=types.GenerateContentConfig(
            response_modalities=["AUDIO"],
            speech_config=types.SpeechConfig(voice_config=types.VoiceConfig(
                prebuilt_voice_config=types.PrebuiltVoiceConfig(voice_name="Charon")
            )),
        ),
    )
    parts = [part.inline_data for part in response.parts or [] if part.inline_data and part.inline_data.data]
    if len(parts) != 1:
        raise ValueError("Unexpected speech output")
    data = parts[0].data
    output = os.environ["PROUZAL_SPEECH_FILE"]
    if data.startswith(b"RIFF") and data[8:12] == b"WAVE":
        with open(output, "wb") as destination:
            destination.write(data)
        return
    mime = parts[0].mime_type or ""
    if not mime.lower().startswith("audio/l16"):
        raise ValueError("Unexpected speech format")
    match = re.search(r"rate=(\d+)", mime)
    sample_rate = int(match.group(1)) if match else 24000
    if not 8000 <= sample_rate <= 48000:
        raise ValueError("Unsupported speech sample rate")
    with wave.open(output, "wb") as destination:
        destination.setnchannels(1)
        destination.setsampwidth(2)
        destination.setframerate(sample_rate)
        destination.writeframes(data)


if __name__ == "__main__":
    main()
