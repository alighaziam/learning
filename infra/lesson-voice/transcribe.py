import os
import sys
from pathlib import Path

import av
import numpy as np
from faster_whisper import WhisperModel


def read_audio(path):
    chunks = []
    samples = 0
    with av.open(str(path), mode="r") as container:
        if not container.streams.audio:
            raise ValueError("No audio stream")
        resampler = av.AudioResampler(format="s16", layout="mono", rate=16000)
        for frame in container.decode(container.streams.audio[0]):
            for converted in resampler.resample(frame):
                chunk = converted.to_ndarray().reshape(-1)
                samples += chunk.size
                if samples > 16000 * 300:
                    raise ValueError("Audio exceeds five minutes")
                chunks.append(chunk.copy())
        for converted in resampler.resample(None):
            chunk = converted.to_ndarray().reshape(-1)
            samples += chunk.size
            if samples > 16000 * 300:
                raise ValueError("Audio exceeds five minutes")
            chunks.append(chunk.copy())
    if not chunks:
        raise ValueError("Empty audio")
    return np.concatenate(chunks).astype(np.float32) / 32768.0


def main():
    try:
        audio = read_audio(Path(os.environ["PROUZAL_AUDIO_FILE"]))
    except (ValueError, av.error.FFmpegError):
        return 2
    model_path = Path(__file__).resolve().parents[2] / "tmp/lesson-voice/asr"
    model = WhisperModel(str(model_path), device="cpu", compute_type="int8", cpu_threads=2, local_files_only=True)
    segments, _ = model.transcribe(audio, language="fa", beam_size=1, vad_filter=True, condition_on_previous_text=False)
    transcript = " ".join(segment.text.strip() for segment in segments).strip()
    if not transcript:
        return 3
    if len(transcript) > 3000:
        return 4
    Path(os.environ["PROUZAL_TRANSCRIPT_FILE"]).write_text(transcript, encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
