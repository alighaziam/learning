import { HttpClient } from '@angular/common/http';
import { Component, inject, OnDestroy, signal } from '@angular/core';

interface Enrollment { id: string; courseId: string; status: string; }
interface Lesson { id: string; title: string; summary: string; body: string; }
interface Media { name: string; contentType: string; }
const SAMPLE_LESSONS: Lesson[] = [
  {id:'sample-math',title:'ریاضی: جمع عددها',summary:'پایه دوم · جمع را با مثال یاد بگیریم',body:'🌟 جمع یعنی کنار هم گذاشتن.\n\nاگر ۳ سیب داشته باشیم و ۲ سیب دیگر بگیریم، چند سیب داریم؟\n\n۳ + ۲ = ۵ 🍎\n\nتمرین: ۴ مداد داری و ۳ مداد دیگر می‌گیری. حالا چند مداد داری؟'},
  {id:'sample-science',title:'علوم: سفر قطره آب',summary:'پایه سوم · چرخه آب در طبیعت',body:'💧 خورشید آب دریاها را گرم می‌کند و بخشی از آب بخار می‌شود.\n\nبخار آب بالا می‌رود، سرد می‌شود و ابرها را می‌سازد. وقتی قطره‌ها سنگین شوند، به شکل باران یا برف به زمین برمی‌گردند.\n\nفکر کن: بعد از باران، آب گودال‌ها کجا می‌رود؟'},
  {id:'sample-persian',title:'فارسی: دوستی و مهربانی',summary:'پایه دوم · خواندن و گفت‌وگو',body:'📖 سارا مداد رنگی‌هایش را با دوستش تقسیم کرد. آن‌ها با هم یک باغ زیبا کشیدند.\n\nمهربانی یعنی به احساس دیگران توجه کنیم و در کارهای خوب به هم کمک کنیم.\n\nگفت‌وگو: تو چطور می‌توانی به دوستت کمک کنی؟'}
];

@Component({
  selector: 'pz-my-lessons', standalone: true,
  template: `
    <section class="panel" dir="rtl"><h1>📚 درس‌های من</h1><p>دوره‌ای را که در آن ثبت‌نام کرده‌ای انتخاب کن.</p>
      @if (error()) { <p role="alert">{{error()}}</p> }
      @if (loading()) { <p role="status">در حال دریافت اطلاعات...</p> }
      <div class="choices">@for (item of enrollments(); track item.id) { @if (item.status !== 'CANCELLED') { <button class="btn btn-quiet" (click)="openCourse(item.courseId)">دوره {{item.courseId}}</button> } } @empty { @if (!loading()) { <p>هنوز در دوره‌ای ثبت‌نام نکرده‌ای.</p> } }</div>
      @if (totalPages() > 1) { <div class="choices"><button class="btn btn-quiet" [disabled]="page() === 0" (click)="loadEnrollments(page() - 1)">صفحه قبل</button><span>صفحه {{page() + 1}} از {{totalPages()}}</span><button class="btn btn-quiet" [disabled]="page() + 1 >= totalPages()" (click)="loadEnrollments(page() + 1)">صفحه بعد</button></div> }
      <h2>🌈 چند درس نمونه</h2><p>این نمونه‌ها برای آشنایی با تخته هستند و به دوره‌ای ثبت نشده‌اند.</p><div class="choices">@for (lesson of samples; track lesson.id) { <button class="btn btn-quiet" (click)="openSample(lesson)">{{lesson.title}}</button> }</div>
      @if (courseId()) { <h2>درس‌های منتشرشده</h2><div class="choices">@for (lesson of lessons(); track lesson.id) { <button class="btn btn-quiet" (click)="openLesson(lesson)">{{lesson.title}}</button> } @empty { @if (!loading()) { <p>درسی برای نمایش وجود ندارد.</p> } }</div> }
      @if (selected()) { <article><h2>{{selected()?.title}}</h2><p>{{selected()?.summary}}</p><div class="blackboard"><p class="lesson-body">{{selected()?.body}}</p></div>@if (!sampleSelected()) {<h3>رسانه‌های درس</h3><div class="choices">@for (item of media(); track item.name) { <button class="btn btn-quiet" (click)="showMedia(item)">{{item.contentType.startsWith('image/') ? '🖼️ تصویر' : item.contentType.startsWith('audio/') ? '🎧 صدا' : '🎬 ویدیو'}}</button> } @empty { @if (!loading()) { <p>فایلی برای این درس موجود نیست.</p> } }</div>}
        @if (mediaUrl()) { @if (mediaType().startsWith('image/')) { <img [src]="mediaUrl()" alt="تصویر آموزشی درس"> } @else if (mediaType().startsWith('audio/')) { <audio [src]="mediaUrl()" controls></audio> } @else { <video [src]="mediaUrl()" controls></video> } }
      </article> }
    </section>
  `,
  styles: [`.choices{display:flex;flex-wrap:wrap;gap:.7rem;margin:1rem 0}article{margin-top:2rem}.blackboard{background:#17483e;color:#fff9dd;border:10px solid #a66b39;border-radius:14px;padding:clamp(1rem,4vw,2.5rem);box-shadow:inset 0 0 32px #102f29,0 8px 20px #0002}.lesson-body{white-space:pre-wrap;line-height:2.1;font-size:1.12rem;margin:0}img,video{display:block;max-width:100%;max-height:500px;margin:1rem auto}`]
})
export class MyLessonsComponent implements OnDestroy {
  private readonly http = inject(HttpClient);
  readonly enrollments = signal<Enrollment[]>([]); readonly lessons = signal<Lesson[]>([]); readonly media = signal<Media[]>([]);
  readonly courseId = signal(''); readonly selected = signal<Lesson | null>(null); readonly loading = signal(false); readonly error = signal('');
  readonly page = signal(0); readonly totalPages = signal(0);
  readonly mediaUrl = signal(''); readonly mediaType = signal('');
  readonly samples = SAMPLE_LESSONS; readonly sampleSelected = signal(false);
  private requestId = 0;
  constructor() { this.loadEnrollments(0); }
  loadEnrollments(page: number): void {
    const requestId = ++this.requestId; this.clearMedia(); this.courseId.set(''); this.selected.set(null); this.loading.set(true); this.error.set('');
    this.http.get<{items: Enrollment[]; totalPages: number}>('/api/v1/me/learning/enrollments', {params: {size: 20, page}}).subscribe({next: result => {if (requestId !== this.requestId) return; this.page.set(page); this.totalPages.set(result.totalPages); this.enrollments.set(result.items); this.loading.set(false);}, error: () => {if (requestId !== this.requestId) return; this.error.set('دریافت دوره‌ها ناموفق بود.'); this.loading.set(false);}});
  }
  openCourse(courseId: string): void {
    const requestId = ++this.requestId; this.clearMedia(); this.courseId.set(courseId); this.selected.set(null); this.lessons.set([]); this.media.set([]); this.loading.set(true); this.error.set('');
    this.http.get<Lesson[]>(this.courseUrl()).subscribe({next: result => {if (requestId !== this.requestId) return; this.lessons.set(result); this.loading.set(false);}, error: () => {if (requestId !== this.requestId) return; this.error.set('دریافت درس‌ها ناموفق بود.'); this.loading.set(false);}});
  }
  openLesson(lesson: Lesson): void {
    const requestId = ++this.requestId; this.sampleSelected.set(false); this.clearMedia(); this.selected.set(lesson); this.media.set([]); this.loading.set(true); this.error.set('');
    this.http.get<Media[]>(this.mediaEndpoint()).subscribe({next: result => {if (requestId !== this.requestId) return; this.media.set(result); this.loading.set(false);}, error: () => {if (requestId !== this.requestId) return; this.error.set('دریافت فایل‌های درس ناموفق بود.'); this.loading.set(false);}});
  }
  openSample(lesson: Lesson): void { ++this.requestId; this.clearMedia(); this.selected.set(lesson); this.sampleSelected.set(true); this.media.set([]); this.loading.set(false); this.error.set(''); }
  showMedia(item: Media): void {
    const requestId = ++this.requestId; this.clearMedia(); this.loading.set(true); this.error.set('');
    this.http.get(this.mediaEndpoint() + '/' + encodeURIComponent(item.name), {responseType: 'blob'}).subscribe({next: blob => {if (requestId !== this.requestId) return; this.mediaType.set(item.contentType); this.mediaUrl.set(URL.createObjectURL(blob)); this.loading.set(false);}, error: () => {if (requestId !== this.requestId) return; this.error.set('نمایش فایل ناموفق بود.'); this.loading.set(false);}});
  }
  ngOnDestroy(): void { ++this.requestId; this.clearMedia(); }
  private courseUrl(): string { return '/api/v1/me/courses/' + encodeURIComponent(this.courseId()) + '/lessons'; }
  private mediaEndpoint(): string { return this.courseUrl() + '/' + encodeURIComponent(this.selected()!.id) + '/media'; }
  private clearMedia(): void { if (this.mediaUrl()) URL.revokeObjectURL(this.mediaUrl()); this.mediaUrl.set(''); this.mediaType.set(''); }
}
