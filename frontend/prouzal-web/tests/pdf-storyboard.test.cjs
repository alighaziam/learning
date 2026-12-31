const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const Module = require('node:module');
const ts = require('typescript');

const source = fs.readFileSync(path.join(__dirname, '../src/app/pages/pdf-storyboard.ts'), 'utf8');
const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText;
const loaded = new Module('pdf-storyboard', module);
loaded._compile(compiled, 'pdf-storyboard.js');
const { extractStoryboard, suggestedVoice, splitDialogueScene, dialogueSpeech } = loaded.exports;

test('separates teacher and student turns without losing the scene image', () => {
  const scene = {title:'جمع', source:'', narration:'معلم: دو و سه چند می‌شود؟\nدانش‌آموز: پنج!\nمعلم: آفرین', seconds:15, imageUrl:'blob:image', voice:'fa_charon'};
  const turns = splitDialogueScene(scene);
  assert.deepEqual(turns.map(turn => turn.voice), ['fa_charon', 'fa_child', 'fa_charon']);
  assert.equal(turns[1].imageUrl, 'blob:image');
  assert.equal(dialogueSpeech(turns[0].narration), 'دو و سه چند می‌شود؟');
  assert.equal(splitDialogueScene({...scene, narration:'توضیح معمولی'})[0].narration, 'توضیح معمولی');
});

test('suggests a scene voice from the first named speaker', () => {
  assert.equal(suggestedVoice('پدر: سلام بچه‌ها'), 'fa_male');
  assert.equal(suggestedVoice('کودک: سلام'), 'fa_child');
  assert.equal(suggestedVoice('مادر: سلام'), 'fa_female');
  assert.equal(suggestedVoice('متن معمولی'), 'fa_female');
});

test('separates scenario headings and keeps the original source for review', () => {
  const result = extractStoryboard('عنوان محتوا: ریاضی\nصحنه اول: شروع داستان\nفضای تصویری:\nکلاس\nدیالوگ:\nمعلم: سلام بچهها\nخط دوم\nصحنه دوم: تمرین\nگویندگی:\nعددها را مقایسه کنید.');
  assert.equal(result.length, 2);
  assert.equal(result[0].title, 'صحنه اول: شروع داستان');
  assert.match(result[0].source, /فضای تصویری/);
  assert.match(result[0].narration, /معلم: سلام/);
  assert.equal(result[1].narration, 'عددها را مقایسه کنید.');
});

test('accepts section headings and marks narration that needs shortening', () => {
  const result = extractStoryboard('بخش اول: مثال\nگویندگی:\n' + 'آ'.repeat(3200));
  assert.equal(result.length, 1);
  assert.equal(result[0].narration.length, 3000);
  assert.equal(result[0].narrationTruncated, true);
  assert.ok(result[0].source.length > result[0].narration.length);
  assert.deepEqual(extractStoryboard('متن بدون عنوان صحنه'), []);
});
