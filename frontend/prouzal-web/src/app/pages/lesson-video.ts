export interface LessonVideoInput {
  title: string;
  scenario: string;
  question: string;
  imageUrl: string;
  audioUrl: string;
  secondsPerScene: number;
  scenes?: { text: string; seconds: number }[];
  pdfPages?: { image: string; caption: string; seconds: number }[];
  storyScenes?: {title:string; narration:string; seconds:number; imageUrl:string; source?:string}[];
  sceneAudioUrls?: string[];
}

export async function createLessonVideo(input: LessonVideoInput, signal: AbortSignal): Promise<Blob> {
  if (typeof MediaRecorder === 'undefined' || !MediaRecorder.isTypeSupported('video/webm')) {
    throw new Error('مرورگر شما ساخت ویدئوی WebM را پشتیبانی نمی‌کند.');
  }
  const canvas = document.createElement('canvas');
  const isStory = !!input.storyScenes?.length;
  const isPdf = !!input.pdfPages?.length && !isStory;
  const portrait = isPdf || isStory;
  canvas.width = portrait ? 720 : 1280; canvas.height = portrait ? 1280 : 720;
  const context = canvas.getContext('2d');
  if (!context || typeof canvas.captureStream !== 'function') throw new Error('ساخت ویدئو در این مرورگر پشتیبانی نمی‌شود.');
  context.direction = 'rtl'; context.textAlign = 'right'; context.font = '36px sans-serif';
  const pages: string[][] = [];
  const times: number[] = [];
  for (const scene of isStory ? input.storyScenes!.map(item => ({text:'', seconds:item.seconds})) : isPdf ? input.pdfPages!.map(page => ({ text: '', seconds: page.seconds })) : input.scenes?.length ? input.scenes : [{ text: input.scenario, seconds: input.secondsPerScene }]) {
    const lines = wrapText(context, scene.text, 810);
    for (let index = 0; index < lines.length; index += 7) { pages.push(lines.slice(index, index + 7)); times.push(scene.seconds); }
  }
  if (input.question && !portrait) { pages.push(['پرسش:', ...wrapText(context, input.question, 810)]); times.push(input.secondsPerScene); }
  if (pages.length > 24) throw new Error('متن برای ساخت ویدئو طولانی است؛ آن را کوتاه‌تر کن.');

  let audioContext: AudioContext | undefined;
  const sources: AudioBufferSourceNode[] = [];
  let stream: MediaStream | undefined;
  let recorder: MediaRecorder | undefined;
  let interval: number | undefined;
  let timeout: number | undefined;
  let abortHandler: (() => void) | undefined;
  try {
    if (input.audioUrl || input.sceneAudioUrls?.length) {
      audioContext = new AudioContext();
      await audioContext.resume();
    }
    const image = input.imageUrl ? await loadImage(input.imageUrl) : undefined;
    const pdfImages = isPdf ? await Promise.all(input.pdfPages!.map(page => loadImage(page.image))) : [];
    const storyImages = isStory ? await Promise.all(input.storyScenes!.map(scene => {
      if (scene.imageUrl) return loadImage(scene.imageUrl);
      const asset = lessonImageForText(`${scene.title}\n${scene.source || ''}\n${scene.narration}`);
      return asset ? loadImage(asset).catch(() => undefined) : Promise.resolve(undefined);
    })) : [];
    let audio: AudioBuffer | undefined;
    const sceneAudio: AudioBuffer[] = [];
    if (audioContext && input.audioUrl) {
      const response = await fetch(input.audioUrl, { signal });
      audio = await audioContext.decodeAudioData(await response.arrayBuffer());
      if (!Number.isFinite(audio.duration) || audio.duration > 300) throw new Error('صدای انتخابی باید حداکثر پنج دقیقه باشد.');
    }
    if (audioContext && input.sceneAudioUrls?.length) {
      if (input.sceneAudioUrls.length !== pages.length) throw new Error('صدای همه صحنه‌ها آماده نیست.');
      for (const url of input.sceneAudioUrls) {
        const response = await fetch(url, {signal});
        sceneAudio.push(await audioContext.decodeAudioData(await response.arrayBuffer()));
      }
      sceneAudio.forEach((buffer, index) => { times[index] = Math.max(3, buffer.duration + .35); });
      if (times.reduce((sum, seconds) => sum + seconds, 0) > 300) throw new Error('مجموع صدای صحنه‌ها باید حداکثر پنج دقیقه باشد.');
    }
    if (signal.aborted) throw new DOMException('Cancelled', 'AbortError');
    const baseDuration = times.reduce((sum, seconds) => sum + seconds, 0);
    const duration = Math.max(baseDuration, audio?.duration ?? 0);
    const paint = (elapsed: number): void => {
      let page = 0, remaining = elapsed / duration * baseDuration;
      while (page < pages.length - 1 && remaining >= times[page]) { remaining -= times[page]; page++; }
      if (isStory) {
        drawStoryFrame(context, input, storyImages[page], page, elapsed, duration, remaining / times[page]);
        return;
      }
      if (pdfImages.length) {
        drawPdfFrame(context, input, pdfImages[page], page, elapsed, duration, remaining / times[page]);
        return;
      }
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
      context.fillStyle = '#28243d'; context.font = '36px sans-serif';
      pages[page].forEach((line, index) => context.fillText(line, 1190, 210 + index * 60));
      context.fillStyle = '#6557d9'; context.font = '24px sans-serif'; context.fillText(`${page + 1} / ${pages.length}`, 1190, 625);
    };
    paint(0);
    stream = canvas.captureStream(24);
    if (audioContext && (audio || sceneAudio.length)) {
      const destination = audioContext.createMediaStreamDestination();
      for (const buffer of audio ? [audio] : sceneAudio) {
        const source = audioContext.createBufferSource(); source.buffer = buffer; source.connect(destination); sources.push(source);
      }
      for (const track of destination.stream.getAudioTracks()) stream.addTrack(track);
    }
    recorder = new MediaRecorder(stream, { mimeType: 'video/webm', ...(portrait ? {videoBitsPerSecond: 900_000} : {}) });
    const chunks: Blob[] = [];
    const result = new Promise<Blob>((resolve, reject) => {
      recorder!.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
      recorder!.onerror = () => reject(new Error('ضبط ویدئو ناموفق بود.'));
      recorder!.onstop = () => signal.aborted ? reject(new DOMException('Cancelled', 'AbortError')) : resolve(new Blob(chunks, { type: 'video/webm' }));
      abortHandler = () => { if (recorder?.state === 'recording') recorder.stop(); else reject(new DOMException('Cancelled', 'AbortError')); };
      signal.addEventListener('abort', abortHandler, { once: true });
    });
    recorder.start();
    let startOffset = 0;
    sources.forEach((source, index) => { source.start(audioContext!.currentTime + startOffset); if (sceneAudio.length) startOffset += times[index]; });
    const started = performance.now();
    interval = window.setInterval(() => paint(Math.min(duration, (performance.now() - started) / 1000)), 1000 / 24);
    timeout = window.setTimeout(() => { if (recorder?.state === 'recording') recorder.stop(); }, duration * 1000);
    return await result;
  } finally {
    if (abortHandler) signal.removeEventListener('abort', abortHandler);
    if (interval !== undefined) clearInterval(interval);
    if (timeout !== undefined) clearTimeout(timeout);
    if (recorder?.state === 'recording') recorder.stop();
    sources.forEach(source => { try { source.stop(); } catch { } source.disconnect(); }); stream?.getTracks().forEach(track => track.stop());
    if (audioContext) await audioContext.close();
  }
}

function drawStoryFrame(context: CanvasRenderingContext2D, input: LessonVideoInput, image: HTMLImageElement | undefined, page: number, elapsed: number, duration: number, pageProgress: number): void {
  const scene = input.storyScenes![page];
  const background = context.createLinearGradient(0, 0, 720, 1280);
  background.addColorStop(0, '#152b50'); background.addColorStop(1, '#225e69');
  context.fillStyle = background; context.fillRect(0, 0, 720, 1280);
  for (let index = 0; index < 14; index++) {
    context.fillStyle = index % 2 ? '#92e5ed19' : '#ffe29b16';
    context.beginPath(); context.arc((index * 187 + 50) % 720, (index * 271 + 70 + elapsed * 2) % 1280, 3 + index % 4, 0, Math.PI * 2); context.fill();
  }
  context.fillStyle = '#10243d'; context.beginPath(); context.roundRect(24, 24, 672, 105, 20); context.fill();
  context.direction = 'rtl'; context.textAlign = 'right';
  context.fillStyle = '#9adcf0'; context.font = '22px sans-serif'; context.fillText(input.title, 668, 60, 620);
  context.fillStyle = '#ffe9a6'; context.font = 'bold 28px sans-serif'; context.fillText(scene.title, 668, 101, 620);
  context.fillStyle = '#0e2944'; context.beginPath(); context.roundRect(24, 150, 672, 690, 24); context.fill();
  if (image) {
    context.save(); context.beginPath(); context.roundRect(32, 158, 656, 674, 18); context.clip();
    const scale = Math.min(656 / image.naturalWidth, 674 / image.naturalHeight);
    const zoom = 1 + .025 * Math.max(0, Math.min(1, pageProgress));
    const width = image.naturalWidth * scale * zoom, height = image.naturalHeight * scale * zoom;
    context.drawImage(image, (720 - width) / 2, 495 - height / 2, width, height); context.restore();
  } else {
    drawLessonIllustration(context, `${scene.title}\n${scene.source || ''}\n${scene.narration}`, elapsed);
  }
  context.fillStyle = '#10243d'; context.beginPath(); context.roundRect(24, 860, 672, 328, 24); context.fill();
  context.strokeStyle = '#80bed04d'; context.lineWidth = 2; context.stroke();
  context.fillStyle = '#91d5e9'; context.font = '22px sans-serif';
  context.fillText(`صحنه ${new Intl.NumberFormat('fa-IR').format(page + 1)} از ${new Intl.NumberFormat('fa-IR').format(input.storyScenes!.length)}`, 662, 906);
  context.font = '29px sans-serif'; context.fillStyle = '#f2f7ff';
  const lines = wrapText(context, scene.narration.trim() || (input.audioUrl || input.sceneAudioUrls?.length ? 'صدای درس در حال پخش است.' : 'متن این صحنه را تکمیل کنید.'), 600);
  const groups = Math.ceil(lines.length / 5);
  const group = Math.min(groups - 1, Math.floor(Math.max(0, pageProgress) * groups));
  const groupProgress = Math.min(1, Math.max(0, pageProgress * groups - group));
  typewriterLines(lines.slice(group * 5, group * 5 + 5), groupProgress).forEach((line, index) => context.fillText(line, 662, 958 + index * 41, 600));
  context.fillStyle = '#ffffff35'; context.beginPath(); context.roundRect(24, 1223, 672, 10, 5); context.fill();
  context.fillStyle = '#72dcf3'; context.beginPath(); context.roundRect(24, 1223, Math.max(1, 672 * Math.min(1, elapsed / duration)), 10, 5); context.fill();
}

export function typewriterLines(lines: string[], progress: number): string[] {
  const characters = lines.map(line => Array.from(line));
  const total = characters.reduce((sum, line) => sum + line.length, 0);
  let remaining = Math.floor(total * Math.min(1, Math.max(0, progress) / 0.85));
  return characters.map(line => {
    const visible = line.slice(0, remaining).join('');
    remaining = Math.max(0, remaining - line.length);
    return visible;
  });
}

export function illustrationTheme(text: string): 'math' | 'nature' | 'reading' | 'classroom' {
  if (/عدد|ریاضی|جمع|تفریق|ضرب|تقسیم|کسر|تقریب|هندسه|زاویه|شمار|رقم/.test(text)) return 'math';
  if (/طبیعت|گیاه|درخت|گل|زمین|حیوان|آب|جنگل|خورشید/.test(text)) return 'nature';
  if (/کتاب|خواندن|داستان|حروف|واژه|نوشتن|ادبیات/.test(text)) return 'reading';
  return 'classroom';
}

export function lessonImageForText(text: string): string {
  const hasTwo = /(?:^|[^\p{L}\p{N}])(?:دو|۲|2)(?![\p{L}\p{N}])/u.test(text);
  const hasThree = /(?:^|[^\p{L}\p{N}])(?:سه|۳|3)(?![\p{L}\p{N}])/u.test(text);
  if (/(?:جمع|به\s*علاوه|\+)/.test(text) && hasTwo && hasThree) return 'assets/lesson-studio/math-story.png';
  if (illustrationTheme(text) === 'math') return 'assets/lesson-studio/classroom.png';
  return '';
}

export function createLessonImage(text: string): Promise<Blob> {
  const canvas = document.createElement('canvas');
  canvas.width = 720; canvas.height = 1000;
  const context = canvas.getContext('2d');
  if (!context) return Promise.reject(new Error('ساخت تصویر در این مرورگر پشتیبانی نمی‌شود.'));
  context.fillStyle = '#152b50'; context.fillRect(0, 0, 720, 1000);
  drawLessonIllustration(context, text, 0);
  return new Promise((resolve, reject) => canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error('ساخت تصویر ناموفق بود.')), 'image/png'));
}

function drawLessonIllustration(context: CanvasRenderingContext2D, text: string, elapsed: number): void {
  const theme = illustrationTheme(text);
  const palettes = {
    math: ['#e3f5fc', '#c5e4f4', '#385d8c'],
    nature: ['#e5f5df', '#b9dba9', '#38785c'],
    reading: ['#fff0df', '#f4d6b7', '#966148'],
    classroom: ['#f4edff', '#d9cff2', '#6f619f']
  };
  const [sky, floor, accent] = palettes[theme];
  context.fillStyle = sky; context.beginPath(); context.roundRect(32, 158, 656, 674, 18); context.fill();
  context.fillStyle = floor; context.fillRect(32, 635, 656, 180);
  context.fillStyle = '#ffffffaa'; context.beginPath(); context.roundRect(95, 215, 530, 300, 26); context.fill();
  context.fillStyle = accent; context.beginPath(); context.roundRect(110, 230, 500, 270, 18); context.fill();
  context.fillStyle = '#ffffffdd'; context.textAlign = 'center';
  if (theme === 'math') {
    const numbers = [...text.matchAll(/[-−]?[۰-۹٠-٩0-9]+(?:[٫.,][۰-۹٠-٩0-9]+)?/g)].map(match => match[0]).slice(0, 3);
    const symbols = numbers.length ? numbers : ['۱', '۲', '۳'];
    context.font = 'bold 76px sans-serif';
    symbols.forEach((symbol, index) => context.fillText(symbol, 360 + (index - (symbols.length - 1) / 2) * 145, 390 + 9 * Math.sin(elapsed * 1.4 + index), 130));
  } else {
    const icons = theme === 'nature' ? ['🌿', '☀', '🌱'] : theme === 'reading' ? ['📖', '✦', '✎'] : ['✦', '✎', '★'];
    context.font = '76px sans-serif';
    icons.forEach((icon, index) => context.fillText(icon, 215 + index * 145, 390 + 9 * Math.sin(elapsed * 1.4 + index), 125));
  }
  for (let index = 0; index < 3; index++) {
    const x = 200 + index * 160;
    const bounce = 4 * Math.sin(elapsed * 2 + index);
    context.fillStyle = ['#f0a87e', '#d89a75', '#efc095'][index];
    context.beginPath(); context.arc(x, 595 + bounce, 37, 0, Math.PI * 2); context.fill();
    context.fillStyle = '#443c4e'; context.beginPath(); context.arc(x - 11, 589 + bounce, 4, 0, Math.PI * 2); context.arc(x + 11, 589 + bounce, 4, 0, Math.PI * 2); context.fill();
    context.fillStyle = ['#e56f72', '#668fd0', '#70b49c'][index];
    context.beginPath(); context.roundRect(x - 48, 632 + bounce, 96, 108, 32); context.fill();
  }
  context.fillStyle = '#ffffffaa'; context.beginPath(); context.roundRect(115, 750, 490, 28, 14); context.fill();
  context.textAlign = 'right';
}

function drawPdfFrame(context: CanvasRenderingContext2D, input: LessonVideoInput, image: HTMLImageElement, page: number, elapsed: number, duration: number, pageProgress: number): void {
  const background = context.createLinearGradient(0, 0, 720, 1280);
  background.addColorStop(0, '#102a4b'); background.addColorStop(1, '#244a69');
  context.fillStyle = background; context.fillRect(0, 0, 720, 1280);
  context.fillStyle = '#ffffff0c';
  for (let index = 0; index < 12; index++) {
    context.beginPath(); context.arc((index * 193 + 60) % 720, (index * 317 + 45) % 1280, index % 3 + 2, 0, Math.PI * 2); context.fill();
  }
  context.fillStyle = '#10243d'; context.beginPath(); context.roundRect(24, 24, 672, 92, 20); context.fill();
  context.textAlign = 'right'; context.direction = 'rtl';
  context.fillStyle = '#8fd9ef'; context.font = '22px sans-serif'; context.fillText('کارگاه آموزش  /  درس تصویری', 670, 58, 620);
  context.fillStyle = '#fff0b2'; context.font = 'bold 30px sans-serif'; context.fillText(input.title, 670, 96, 620);
  context.fillStyle = '#edf4fb'; context.beginPath(); context.roundRect(24, 136, 672, 760, 24); context.fill();
  context.save(); context.beginPath(); context.roundRect(32, 144, 656, 744, 18); context.clip();
  const scale = Math.min(640 / image.naturalWidth, 728 / image.naturalHeight);
  const zoom = 1 + 0.015 * Math.min(1, Math.max(0, pageProgress));
  const width = image.naturalWidth * scale * zoom, height = image.naturalHeight * scale * zoom;
  context.drawImage(image, (720 - width) / 2, 516 - height / 2, width, height); context.restore();
  context.fillStyle = '#10243d'; context.beginPath(); context.roundRect(24, 914, 672, 280, 24); context.fill();
  context.strokeStyle = '#80bed04d'; context.lineWidth = 2; context.stroke();
  context.fillStyle = '#91d5e9'; context.font = '23px sans-serif';
  context.fillText(`صفحه ${new Intl.NumberFormat('fa-IR').format(page + 1)} از ${new Intl.NumberFormat('fa-IR').format(input.pdfPages!.length)}`, 662, 960);
  context.fillStyle = '#f2f7ff'; context.font = '29px sans-serif';
  const caption = input.pdfPages![page].caption.trim();
  const lines = wrapText(context, caption || 'توضیحات این بخش را در فایل آموزشی ببینید.', 600);
  lines.slice(0, 5).forEach((line, index) => context.fillText(index === 4 && lines.length > 5 ? line + '…' : line, 662, 1014 + index * 37, 600));
  context.fillStyle = '#ffffff35'; context.beginPath(); context.roundRect(24, 1223, 672, 10, 5); context.fill();
  context.fillStyle = '#72dcf3'; context.beginPath(); context.roundRect(24, 1223, Math.max(1, 672 * Math.min(1, elapsed / duration)), 10, 5); context.fill();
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
