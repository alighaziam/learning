export interface StoryboardScene {
  title: string;
  source: string;
  narration: string;
  seconds: number;
  imageUrl: string;
  imagePrompt?: string;
  audioUrl?: string;
  voice?: 'fa_male' | 'fa_female' | 'fa_child' | 'fa_charon';
  narrationTruncated: boolean;
  narrationFallback: boolean;
}

export function suggestedVoice(text: string): 'fa_male' | 'fa_female' | 'fa_child' {
  const firstSpeaker = text.match(/(?:^|\n)\s*(پدر|مرد|معلم مرد|پسر|دختر|کودک|بچه|مادر|زن|معلم زن)\s*[:：]/)?.[1];
  if (firstSpeaker && /^(پسر|دختر|کودک|بچه)$/.test(firstSpeaker)) return 'fa_child';
  if (firstSpeaker && /^(پدر|مرد|معلم مرد)$/.test(firstSpeaker)) return 'fa_male';
  return 'fa_female';
}

export function extractStoryboard(text: string): StoryboardScene[] {
  const headings = /^(?:صحنه|بخش)\s+(?:اول|دوم|سوم|چهارم|پنجم|ششم|هفتم|هشتم|نهم|دهم|یازدهم|دوازدهم|[۰-۹٠-٩\d]+)\s*[:：]/;
  const sections: {title:string; lines:string[]}[] = [];
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim();
    if (headings.test(line)) sections.push({title:line.replace(/\s+زمان\s*:.*/, '').slice(0, 100), lines:[]});
    else if (sections.length) sections[sections.length - 1].lines.push(line);
  }
  return sections.map(section => {
    let speech = false;
    const lines: string[] = [];
    for (const line of section.lines) {
      if (/^(?:دیالوگ|گویندگی|گفتگو)/.test(line)) { speech = true; continue; }
      if (/^(?:تصویر|انیمیشن|فضای تصویری|زمان|عنوان روی صفحه|نکته تصویری|مرحله)/.test(line)) { speech = false; continue; }
      if (line && (speech || (/^[\p{Script=Arabic}\p{M}\s\u200c]{1,24}:\s*\S/u.test(line) && !/^(?:عدد|رقم|نتیجه|نکته|مثال|پاسخ|پرسش|کیف|کفش|دفتر)/.test(line)))) lines.push(line);
    }
    const speechText = lines.join('\n').trim();
    const fallback = section.lines.filter(line => line && !/^(?:زمان|فضای تصویری|تصویر و انیمیشن|انیمیشن|---)/.test(line)).join('\n').trim();
    const candidate = speechText || fallback;
    return {title:section.title, source:section.lines.join('\n').trim(), narration:candidate.slice(0, 3000), seconds:15, imageUrl:'', narrationTruncated:candidate.length > 3000, narrationFallback:!speechText};
  });
}
