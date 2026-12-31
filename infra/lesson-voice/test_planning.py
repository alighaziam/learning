import unittest

from plan_scenes import plan_scenes
from render_video import explicit_addition, typed_captions
from generate_image import build_prompt


class PlanningTest(unittest.TestCase):
    def test_dialogue_speakers_remain_on_separate_lines(self):
        scenes = plan_scenes("معلم: دو و سه چند می‌شود؟\nدانش‌آموز: پنج می‌شود!")
        self.assertIn("\nدانش‌آموز:", scenes[0]["text"])

    def test_long_text_is_preserved_across_scenes(self):
        text = ("عدد دو و سه را جمع می‌کنیم. " * 80).strip()
        scenes = plan_scenes(text)
        self.assertGreater(len(scenes), 1)
        self.assertEqual(" ".join(scene["text"] for scene in scenes), text)
        self.assertTrue(all(3 <= scene["seconds"] <= 120 for scene in scenes))

    def test_equation_is_only_taken_from_explicit_text(self):
        self.assertEqual(explicit_addition("دو به علاوه سه برابر پنج است."), "2 + 3 = 5")
        self.assertIsNone(explicit_addition("جمع دو عدد را یاد می‌گیریم."))

    def test_caption_text_appears_incrementally(self):
        subtitles = typed_captions([{"text": "سلام دوست من"}], 4)
        events = [line for line in subtitles.splitlines() if line.startswith("Dialogue:")]
        self.assertGreater(len(events), 2)
        self.assertTrue(events[0].endswith("س"))
        self.assertTrue(events[-1].endswith("سلام دوست من"))

    def test_persian_scene_keywords_create_an_english_image_prompt(self):
        prompt = build_prompt("معلم و بچه‌ها در حال یادگیری جمع سیب هستند")
        self.assertIn("teacher", prompt)
        self.assertIn("apples", prompt)
        self.assertIn("mathematics", prompt)


if __name__ == "__main__":
    unittest.main()
