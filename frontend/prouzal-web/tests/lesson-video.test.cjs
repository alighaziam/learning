const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const Module = require('node:module');
const ts = require('typescript');

const source = fs.readFileSync(path.join(__dirname, '../src/app/pages/lesson-video.ts'), 'utf8');
const loaded = new Module('lesson-video', module);
loaded._compile(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText, 'lesson-video.js');

test('selects an illustration theme from the lesson text', () => {
  assert.equal(loaded.exports.illustrationTheme('آموزش تقریب عددها'), 'math');
  assert.equal(loaded.exports.illustrationTheme('رشد گیاه در طبیعت'), 'nature');
  assert.equal(loaded.exports.illustrationTheme('خواندن کتاب'), 'reading');
  assert.equal(loaded.exports.illustrationTheme('گفتگو در کلاس'), 'classroom');
});

test('uses the addition illustration only for the matching example', () => {
  assert.match(loaded.exports.lessonImageForText('جمع دو و سه'), /math-story\.png$/);
  assert.doesNotMatch(loaded.exports.lessonImageForText('جمع ۲۳ رقم'), /math-story\.png$/);
  assert.match(loaded.exports.lessonImageForText('تقریب عددها'), /classroom\.png$/);
  assert.equal(loaded.exports.lessonImageForText('رشد گیاه'), '');
});

test('reveals captions progressively and leaves the complete text visible', () => {
  const lines = ['سلام بچه‌ها', 'امروز ریاضی می‌خوانیم'];
  assert.deepEqual(loaded.exports.typewriterLines(lines, 0), ['', '']);
  const middle = loaded.exports.typewriterLines(lines, .4);
  assert.ok(middle.join('').length > 0 && middle.join('').length < lines.join('').length);
  assert.deepEqual(loaded.exports.typewriterLines(lines, 1), lines);
});

test('creates a downloadable illustration as PNG', async () => {
  const context = {fillRect() {}, beginPath() {}, roundRect() {}, fill() {}, fillText() {}, arc() {}};
  const canvas = {getContext: () => context, toBlob: callback => callback(new Blob(['image'], {type:'image/png'}))};
  const previousDocument = global.document;
  global.document = {createElement: () => canvas};
  try {
    const result = await loaded.exports.createLessonImage('آموزش اعداد');
    assert.equal(result.type, 'image/png');
    assert.equal(canvas.width, 720);
    assert.equal(canvas.height, 1000);
  } finally { global.document = previousDocument; }
});

test('renders a portrait storyboard and returns a video blob', async () => {
  const context = {
    createLinearGradient: () => ({addColorStop() {}}),
    fillRect() {}, beginPath() {}, arc() {}, fill() {}, roundRect() {}, stroke() {},
    fillText() {}, measureText: value => ({width: value.length * 15})
  };
  const canvas = {getContext: () => context, captureStream: () => ({getTracks: () => []})};
  class Recorder {
    static isTypeSupported() { return true; }
    constructor() { this.state = 'inactive'; }
    start() { this.state = 'recording'; this.ondataavailable({data:new Blob(['video'])}); }
    stop() { this.state = 'inactive'; this.onstop(); }
  }
  const originals = {document:global.document, window:global.window, MediaRecorder:global.MediaRecorder};
  global.document = {createElement: () => canvas};
  global.MediaRecorder = Recorder;
  global.window = {setInterval, clearInterval, clearTimeout, setTimeout: callback => setTimeout(callback, 0)};
  try {
    const result = await loaded.exports.createLessonVideo({title:'درس', scenario:'سناریو', question:'', imageUrl:'', audioUrl:'', secondsPerScene:5, storyScenes:[{title:'صحنه اول',narration:'متن آموزش',seconds:5,imageUrl:''}]}, new AbortController().signal);
    assert.equal(canvas.width, 720);
    assert.equal(canvas.height, 1280);
    assert.equal(result.type, 'video/webm');
    assert.ok(result.size > 0);
  } finally {
    Object.assign(global, originals);
  }
});

test('includes an audio-only lesson without inventing a transcript', async () => {
  const captions = [];
  const context = {
    createLinearGradient: () => ({addColorStop() {}}),
    fillRect() {}, beginPath() {}, arc() {}, fill() {}, roundRect() {}, stroke() {},
    fillText(value) { captions.push(value); }, measureText: value => ({width:value.length * 15})
  };
  const tracks = [];
  let started = false;
  const canvas = {getContext: () => context, captureStream: () => ({addTrack: track => tracks.push(track), getTracks: () => []})};
  class AudioContextMock {
    currentTime = 0;
    async resume() {}
    async close() {}
    async decodeAudioData() { return {duration:4}; }
    createMediaStreamDestination() { return {stream:{getAudioTracks: () => ['audio-track']}}; }
    createBufferSource() { return {connect() {}, start() { started = true; }, stop() {}, disconnect() {}}; }
  }
  class Recorder {
    static isTypeSupported() { return true; }
    constructor() { this.state = 'inactive'; }
    start() { this.state = 'recording'; this.ondataavailable({data:new Blob(['video'])}); }
    stop() { this.state = 'inactive'; this.onstop(); }
  }
  const originals = {document:global.document, window:global.window, MediaRecorder:global.MediaRecorder, AudioContext:global.AudioContext, fetch:global.fetch};
  global.document = {createElement: () => canvas};
  global.MediaRecorder = Recorder; global.AudioContext = AudioContextMock;
  global.fetch = async () => ({arrayBuffer: async () => new ArrayBuffer(1)});
  global.window = {setInterval, clearInterval, clearTimeout, setTimeout: callback => setTimeout(callback, 0)};
  try {
    const result = await loaded.exports.createLessonVideo({title:'آموزش صوتی', scenario:'', question:'', imageUrl:'', audioUrl:'blob:voice', secondsPerScene:3, storyScenes:[{title:'درس آموزشی',narration:'',seconds:3,imageUrl:''}]}, new AbortController().signal);
    assert.equal(result.type, 'video/webm');
    assert.deepEqual(tracks, ['audio-track']);
    assert.equal(started, true);
    assert.ok(captions.length > 0);
  } finally { Object.assign(global, originals); }
});
