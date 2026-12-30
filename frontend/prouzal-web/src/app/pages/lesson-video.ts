export interface LessonVideoInput {
  title: string;
  scenario: string;
  question: string;
  imageUrl: string;
  audioUrl: string;
  secondsPerScene: number;
  scenes?: { text: string; seconds: number }[];
}

export async function createLessonVideo(input: LessonVideoInput, signal: AbortSignal): Promise<Blob> {
  if (typeof MediaRecorder === 'undefined' || !MediaRecorder.isTypeSupported('video/webm')) {
    throw new Error('مرورگر شما ساخت ویدئوی WebM را پشتیبانی نمی‌کند.');
  }
  const canvas = document.createElement('canvas');
  canvas.width = 1280; canvas.height = 720;
  const context = canvas.getContext('2d');
  if (!context || typeof canvas.captureStream !== 'function') throw new Error('ساخت ویدئو در این مرورگر پشتیبانی نمی‌شود.');
  context.direction = 'rtl'; context.textAlign = 'right'; context.font = '36px sans-serif';
  const pages: string[][] = [];
  const times: number[] = [];
  for (const scene of input.scenes?.length ? input.scenes : [{ text: input.scenario, seconds: input.secondsPerScene }]) {
    const lines = wrapText(context, scene.text, 810);
    for (let index = 0; index < lines.length; index += 7) { pages.push(lines.slice(index, index + 7)); times.push(scene.seconds); }
  }
  if (input.question) { pages.push(['پرسش:', ...wrapText(context, input.question, 810)]); times.push(input.secondsPerScene); }
  if (pages.length > 24) throw new Error('متن برای ساخت ویدئو طولانی است؛ آن را کوتاه‌تر کن.');

  let audioContext: AudioContext | undefined;
  let source: AudioBufferSourceNode | undefined;
  let stream: MediaStream | undefined;
  let recorder: MediaRecorder | undefined;
  let interval: number | undefined;
  let timeout: number | undefined;
  let abortHandler: (() => void) | undefined;
  try {
    if (input.audioUrl) {
      audioContext = new AudioContext();
      await audioContext.resume();
    }
    const image = input.imageUrl ? await loadImage(input.imageUrl) : undefined;
    let audio: AudioBuffer | undefined;
    if (audioContext) {
      const response = await fetch(input.audioUrl, { signal });
      audio = await audioContext.decodeAudioData(await response.arrayBuffer());
      if (!Number.isFinite(audio.duration) || audio.duration > 120) throw new Error('صدای انتخابی باید حداکثر دو دقیقه باشد.');
    }
    if (signal.aborted) throw new DOMException('Cancelled', 'AbortError');
    const baseDuration = times.reduce((sum, seconds) => sum + seconds, 0);
    const duration = Math.max(baseDuration, audio?.duration ?? 0);
    const paint = (elapsed: number): void => {
      context.fillStyle = '#f4f2ff'; context.fillRect(0, 0, 1280, 720);
      context.fillStyle = '#4b3fa2'; context.fillRect(0, 0, 1280, 105);
      context.fillStyle = '#ffffff'; context.font = 'bold 42px sans-serif';
      context.fillText(input.title, 1210, 68, 1120);
      context.fillStyle = '#ffffff'; context.beginPath(); context.roundRect(35, 135, 1210, 525, 30); context.fill();
      if (image) {
        context.save(); context.beginPath(); context.arc(195, 300, 115, 0, Math.PI * 2); context.clip();
        const size = Math.min(image.naturalWidth, image.naturalHeight);
        const zoom = 1 + 0.08 * (0.5 - 0.5 * Math.cos(elapsed * Math.PI / 4));
        const crop = size / zoom;
        context.drawImage(image, (image.naturalWidth - crop) / 2, (image.naturalHeight - crop) / 2, crop, crop, 80, 185, 230, 230);
        context.restore();
      } else {
        context.fillStyle = '#eeeaff'; context.beginPath(); context.arc(195, 300, 115, 0, Math.PI * 2); context.fill();
        context.fillStyle = '#6557d9'; context.textAlign = 'center'; context.font = '90px sans-serif'; context.fillText('✦', 195, 330); context.textAlign = 'right';
      }
      let page = 0, remaining = elapsed / duration * baseDuration;
      while (page < pages.length - 1 && remaining >= times[page]) { remaining -= times[page]; page++; }
      context.fillStyle = '#28243d'; context.font = '36px sans-serif';
      pages[page].forEach((line, index) => context.fillText(line, 1190, 210 + index * 60));
      context.fillStyle = '#6557d9'; context.font = '24px sans-serif'; context.fillText(`${page + 1} / ${pages.length}`, 1190, 625);
    };
    paint(0);
    stream = canvas.captureStream(24);
    if (audioContext && audio) {
      const destination = audioContext.createMediaStreamDestination();
      source = audioContext.createBufferSource(); source.buffer = audio; source.connect(destination);
      for (const track of destination.stream.getAudioTracks()) stream.addTrack(track);
    }
    recorder = new MediaRecorder(stream, { mimeType: 'video/webm' });
    const chunks: Blob[] = [];
    const result = new Promise<Blob>((resolve, reject) => {
      recorder!.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
      recorder!.onerror = () => reject(new Error('ضبط ویدئو ناموفق بود.'));
      recorder!.onstop = () => signal.aborted ? reject(new DOMException('Cancelled', 'AbortError')) : resolve(new Blob(chunks, { type: 'video/webm' }));
      abortHandler = () => { if (recorder?.state === 'recording') recorder.stop(); else reject(new DOMException('Cancelled', 'AbortError')); };
      signal.addEventListener('abort', abortHandler, { once: true });
    });
    recorder.start(); source?.start();
    const started = performance.now();
    interval = window.setInterval(() => paint(Math.min(duration, (performance.now() - started) / 1000)), 100);
    timeout = window.setTimeout(() => { if (recorder?.state === 'recording') recorder.stop(); }, duration * 1000);
    return await result;
  } finally {
    if (abortHandler) signal.removeEventListener('abort', abortHandler);
    if (interval !== undefined) clearInterval(interval);
    if (timeout !== undefined) clearTimeout(timeout);
    if (recorder?.state === 'recording') recorder.stop();
    source?.disconnect(); stream?.getTracks().forEach(track => track.stop());
    if (audioContext) await audioContext.close();
  }
}

function wrapText(context: CanvasRenderingContext2D, text: string, width: number): string[] {
  const lines: string[] = [];
  for (const paragraph of text.split(/\r?\n/)) {
    let line = '';
    for (const word of paragraph.split(/\s+/).filter(Boolean)) {
      if (context.measureText(word).width > width) {
        if (line) { lines.push(line); line = ''; }
        for (const character of Array.from(word)) {
          if (line && context.measureText(line + character).width > width) { lines.push(line); line = character; }
          else line += character;
        }
        continue;
      }
      const next = line ? line + ' ' + word : word;
      if (line && context.measureText(next).width > width) { lines.push(line); line = word; }
      else line = next;
    }
    lines.push(line);
  }
  return lines.length ? lines : [''];
}

function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error('خواندن تصویر انتخابی ممکن نشد.'));
    image.src = url;
  });
}
