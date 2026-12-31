import io
import os
import tempfile
import unittest
import wave
from types import SimpleNamespace
from unittest.mock import Mock, patch

import charon_speech


class CharonTest(unittest.TestCase):
    def test_pcm_response_is_saved_as_wav(self):
        part = SimpleNamespace(inline_data=SimpleNamespace(data=b"\x00\x00" * 100, mime_type="audio/L16;rate=24000"))
        client = SimpleNamespace(models=SimpleNamespace(generate_content=Mock(return_value=SimpleNamespace(parts=[part]))))
        with tempfile.TemporaryDirectory() as directory:
            output = os.path.join(directory, "speech.wav")
            with patch.dict(os.environ, {"GEMINI_API_KEY": "test-key", "PROUZAL_SPEECH_FILE": output}), \
                 patch("charon_speech.genai.Client", return_value=client), \
                 patch("sys.stdin", io.TextIOWrapper(io.BytesIO("سلام".encode("utf-8")), encoding="utf-8")):
                charon_speech.main()
            with wave.open(output, "rb") as audio:
                self.assertEqual(audio.getframerate(), 24000)
                self.assertEqual(audio.getnframes(), 100)
            request = client.models.generate_content.call_args.kwargs
            self.assertEqual(request["config"].speech_config.voice_config.prebuilt_voice_config.voice_name, "Charon")


if __name__ == "__main__":
    unittest.main()
