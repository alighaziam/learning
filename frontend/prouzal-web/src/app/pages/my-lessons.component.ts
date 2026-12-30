import { HttpClient } from '@angular/common/http';
import { Component, inject, OnDestroy, signal } from '@angular/core';

interface Enrollment { id: string; courseId: string; status: string; }
interface Lesson { id: string; title: string; summary: string; body: string; order: number; }
interface Media { name: string; contentType: string; }
interface LessonProgress { lessonId: string; completed: boolean; positionSeconds: number; }
interface LessonPage { items: Lesson[]; page: number; size: number; totalElements: number; totalPages: number; }
const SAMPLE_LESSONS: Lesson[] = [
  {id:'sample-math',title:'ریاضی: جمع عددها',summary:'پایه دوم · جمع را با مثال یاد بگیریم',body:'🌟 جمع یعنی کنار هم گذاشتن.\n\nاگر ۳ سیب داشته باشیم و ۲ سیب دیگر بگیریم، چند سیب داریم؟\n\n۳ + ۲ = ۵ 🍎\n\nتمرین: ۴ مداد داری و ۳ مداد دیگر می‌گیری. حالا چند مداد داری؟',order:1},
  {id:'sample-science',title:'علوم: سفر قطره آب',summary:'پایه سوم · چرخه آب در طبیعت',body:'💧 خورشید آب دریاها را گرم می‌کند و بخشی از آب بخار می‌شود.\n\nبخار آب بالا می‌رود، سرد می‌شود و ابرها را می‌سازد. وقتی قطره‌ها سنگین شوند، به شکل باران یا برف به زمین برمی‌گردند.\n\nفکر کن: بعد از باران، آب گودال‌ها کجا می‌رود؟',order:2},
  {id:'sample-persian',title:'فارسی: دوستی و مهربانی',summary:'پایه دوم · خواندن و گفت‌وگو',body:'📖 سارا مداد رنگی‌هایش را با دوستش تقسیم کرد. آن‌ها با هم یک باغ زیبا کشیدند.\n\nمهربانی یعنی به احساس دیگران توجه کنیم و در کارهای خوب به هم کمک کنیم.\n\nگفت‌وگو: تو چطور می‌توانی به دوستت کمک کنی؟',order:3}
];

@Component({
  selector: 'pz-my-lessons', standalone: true,
  template: `
    <section class="panel" dir="rtl">
      <h1>📚 درس‌های من</h1><p>برای مشاهده محتوای آموزشی، یکی از دوره‌های فعال خود را انتخاب کن.</p>
      @if (error()) { <p role="alert">{{error()}}</p> }
      @if (loading()) { <p role="status">در حال دریافت اطلاعات...</p> }
      <div class="choices">@for (item of enrollments(); track item.id) {
        @if (item.status !== 'CANCELLED') { <button class="btn btn-quiet" [class.selected]="enrollmentId() === item.id" (click)="openCourse(item)">دوره {{item.courseId}}</button> }
      } @empty { @if (!loading()) { <p>هنوز در دوره‌ای ثبت‌نام نکرده‌ای.</p> } }</div>
      @if (totalPages() > 1) { <div class="pager"><button class="btn btn-quiet" [disabled]="page() === 0" (click)="loadEnrollments(page() - 1)">صفحه قبل</button><span>صفحه {{page() + 1}} از {{totalPages()}}</span><button class="btn btn-quiet" [disabled]="page() + 1 >= totalPages()" (click)="loadEnrollments(page() + 1)">صفحه بعد</button></div> }
      <section class="sample-videos" aria-label="ویدئوهای آموزشی نمونه">
        <h2>🎬 ویدئوهای آموزشی نمونه</h2>
        <p>این ویدئوهای نمونه را برای یادگیری تماشا کن.</p>
        <div class="video-list">
          <article><h3>سفر اعداد صحیح</h3><video controls preload="metadata" src="videos/safar-adad-sahih-charon.mp4">مرورگر شما امکان پخش ویدئو را ندارد.</video></article>
          <article><h3>مأموریت تخریب</h3><video controls preload="metadata" src="videos/mission-taghrib-charon-clean-intro.mp4">مرورگر شما امکان پخش ویدئو را ندارد.</video></article>
        </div>
      </section>
      <h2>🌈 چند درس نمونه</h2><p>این نمونه‌ها برای آشنایی با محیط درس هستند و پیشرفت آن‌ها در کارنامه ثبت نمی‌شود.</p>
      <div class="choices">@for (lesson of samples; track lesson.id) { <button class="btn btn-quiet" (click)="openSample(lesson)">{{lesson.title}}</button> }</div>
      @if (courseId()) {
        <h2>درس‌های منتشرشده</h2>
        <div class="search"><input aria-label="جست‌وجوی درس" placeholder="جست‌وجو در عنوان و شناسه درس..." [value]="lessonQuery()" (input)="lessonQuery.set($any($event.target).value)" (keydown.enter)="searchLessons()"><button class="btn btn-primary" (click)="searchLessons()">جست‌وجو</button></div>
        <div class="lesson-list">@for (lesson of lessons(); track lesson.id) {
          <button class="lesson-choice" [class.active]="selected()?.id === lesson.id" (click)="openLesson(lesson)">
            <span>{{lesson.title}}</span><small>{{progress()[lesson.id]?.completed ? '✓ تکمیل‌شده' : progress()[lesson.id]?.positionSeconds ? 'در حال یادگیری' : 'شروع نشده'}}</small>
          </button>
        } @empty { @if (!loading()) { <p>درسی مطابق جست‌وجوی شما پیدا نشد.</p> } }</div>
        @if (lessonTotalPages() > 1) { <div class="pager"><button class="btn btn-quiet" [disabled]="lessonPage() === 0" (click)="loadLessons(lessonPage() - 1)">درس‌های قبلی</button><span>صفحه {{lessonPage() + 1}} از {{lessonTotalPages()}}</span><button class="btn btn-quiet" [disabled]="lessonPage() + 1 >= lessonTotalPages()" (click)="loadLessons(lessonPage() + 1)">درس‌های بعدی</button></div> }
      }
      @if (selected()) {
        <article>
          <h2>{{selected()?.title}}</h2><p>{{selected()?.summary}}</p>
          <div class="blackboard"><p class="lesson-body">{{selected()?.body}}</p></div>
          @if (!sampleSelected()) {
            <div class="lesson-actions"><span>{{progress()[selected()!.id]?.completed ? 'این درس تکمیل شده است.' : 'پیشرفت این درس به‌صورت خودکار ذخیره می‌شود.'}}</span><button class="btn btn-primary" [disabled]="progress()[selected()!.id]?.completed" (click)="markCompleted()">علامت‌گذاری به‌عنوان تکمیل‌شده</button></div>
            <h3>رسانه‌های درس</h3><div class="choices">@for (item of media(); track item.name) {
              <button class="btn btn-quiet" (click)="showMedia(item)">{{item.contentType.startsWith('image/') ? '🖼️ تصویر' : item.contentType.startsWith('audio/') ? '🎧 صدا' : '🎬 ویدیو'}}</button>
            } @empty { @if (!loading()) { <p>فایلی برای این درس بارگذاری نشده است.</p> } }</div>
          }
          @if (mediaUrl()) {
            @if (mediaType().startsWith('image/')) { <img [src]="mediaUrl()" alt="تصویر آموزشی درس"> }
            @else if (mediaType().startsWith('audio/')) { <audio [src]="mediaUrl()" controls (pause)="savePlayback($event)"></audio> }
            @else { <video [src]="mediaUrl()" controls (loadedmetadata)="resumePlayback($event)" (timeupdate)="trackPlayback($event)" (pause)="savePlayback($event)" (ended)="completePlayback($event)"></video> }
          }
        </article>
      }
    </section>
  `,
  styles: [`
    .choices{display:flex;flex-wrap:wrap;gap:.7rem;margin:1rem 0}.pager{display:flex;align-items:center;justify-content:center;gap:1rem;margin:1rem 0}
    .search{display:flex;gap:.6rem;margin:1rem 0}.search input{flex:1;min-width:0;padding:.75rem 1rem;border:1px solid var(--border,#ddd);border-radius:10px;font:inherit}
    .lesson-list{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:.65rem}.lesson-choice{display:flex;justify-content:space-between;align-items:center;gap:.7rem;text-align:right;padding:.85rem 1rem;border:1px solid var(--border,#ddd);border-radius:10px;background:transparent;color:inherit;font:inherit;cursor:pointer}.lesson-choice.active{border-color:var(--primary,#287b68);background:color-mix(in srgb,var(--primary,#287b68) 9%,transparent)}.lesson-choice small{white-space:nowrap;color:var(--muted,#777)}
    article{margin-top:2rem}.video-list{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,300px),1fr));gap:1rem}.video-list article{margin:0}.video-list video{width:100%;border-radius:10px;background:#111}.blackboard{background:#17483e;color:#fff9dd;border:10px solid #a66b39;border-radius:14px;padding:clamp(1rem,4vw,2.5rem);box-shadow:inset 0 0 32px #102f29,0 8px 20px #0002}.lesson-body{white-space:pre-wrap;line-height:2.1;font-size:1.12rem;margin:0}
    .lesson-actions{display:flex;align-items:center;justify-content:space-between;gap:1rem;flex-wrap:wrap;margin:1rem 0}.lesson-actions span{color:var(--muted,#777)}img,video{display:block;max-width:100%;max-height:500px;margin:1rem auto}
    @media(max-width:600px){.search,.lesson-actions{flex-direction:column;align-items:stretch}.search button,.lesson-actions button{width:100%}}
  `]
})
export class MyLessonsComponent implements OnDestroy {
  private readonly http = inject(HttpClient);
  readonly enrollments = signal<Enrollment[]>([]); readonly lessons = signal<Lesson[]>([]); readonly media = signal<Media[]>([]);
  readonly courseId = signal(''); readonly enrollmentId = signal(''); readonly selected = signal<Lesson | null>(null);
  readonly loading = signal(false); readonly error = signal('');
  readonly page = signal(0); readonly totalPages = signal(0); readonly lessonPage = signal(0); readonly lessonTotalPages = signal(0);
  readonly lessonQuery = signal(''); readonly progress = signal<Partial<Record<string, LessonProgress>>>({});
  readonly mediaUrl = signal(''); readonly mediaType = signal('');
  readonly samples = SAMPLE_LESSONS; readonly sampleSelected = signal(false);
  private requestId = 0; private lastSavedPosition = 0;
  constructor() { this.loadEnrollments(0); }

  loadEnrollments(page: number): void {
    const requestId = ++this.requestId; this.clearMedia(); this.courseId.set(''); this.enrollmentId.set(''); this.selected.set(null); this.loading.set(true); this.error.set('');
    this.http.get<{items: Enrollment[]; totalPages: number}>('/api/v1/me/learning/enrollments', {params: {size: 20, page}}).subscribe({
      next: result => {if (requestId !== this.requestId) return; this.page.set(page); this.totalPages.set(result.totalPages); this.enrollments.set(result.items); this.loading.set(false);},
      error: () => {if (requestId !== this.requestId) return; this.error.set('دریافت دوره‌ها ناموفق بود.'); this.loading.set(false);}
    });
  }

  openCourse(enrollment: Enrollment): void {
    ++this.requestId; this.clearMedia(); this.courseId.set(enrollment.courseId); this.enrollmentId.set(enrollment.id);
    this.selected.set(null); this.lessons.set([]); this.media.set([]); this.progress.set({}); this.lessonQuery.set(''); this.loading.set(true); this.error.set('');
    const selectedEnrollmentId = enrollment.id;
    this.http.get<LessonProgress[]>('/api/v1/me/learning/enrollments/' + encodeURIComponent(selectedEnrollmentId) + '/progress').subscribe({
      next: rows => {if (this.enrollmentId() !== selectedEnrollmentId) return; const mapped: Record<string, LessonProgress> = {}; for (const row of rows) mapped[row.lessonId] = row; this.progress.set(mapped);},
      error: () => {if (this.enrollmentId() === selectedEnrollmentId) this.error.set('دریافت وضعیت پیشرفت درس‌ها ناموفق بود.');}
    });
    this.loadLessons(0);
  }

  loadLessons(page: number): void {
    const requestId = ++this.requestId; this.loading.set(true); this.error.set(''); this.selected.set(null); this.clearMedia();
    const params: Record<string, string | number> = {page, size: 12};
    if (this.lessonQuery().trim()) params['q'] = this.lessonQuery().trim();
    this.http.get<LessonPage>(this.courseUrl(), {params}).subscribe({
      next: result => {if (requestId !== this.requestId) return; this.lessons.set(result.items); this.lessonPage.set(result.page); this.lessonTotalPages.set(result.totalPages); this.loading.set(false);},
      error: () => {if (requestId !== this.requestId) return; this.error.set('دریافت درس‌ها ناموفق بود.'); this.loading.set(false);}
    });
  }

  searchLessons(): void { this.loadLessons(0); }

  openLesson(lesson: Lesson): void {
    const requestId = ++this.requestId; this.sampleSelected.set(false); this.lastSavedPosition = this.progress()[lesson.id]?.positionSeconds ?? 0;
    this.clearMedia(); this.selected.set(lesson); this.media.set([]); this.loading.set(true); this.error.set('');
    this.http.get<Media[]>(this.mediaEndpoint()).subscribe({
      next: result => {if (requestId !== this.requestId) return; this.media.set(result); this.loading.set(false);},
      error: () => {if (requestId !== this.requestId) return; this.error.set('دریافت فایل‌های درس ناموفق بود.'); this.loading.set(false);}
    });
  }

  openSample(lesson: Lesson): void { ++this.requestId; this.clearMedia(); this.selected.set(lesson); this.sampleSelected.set(true); this.media.set([]); this.loading.set(false); this.error.set(''); }

  showMedia(item: Media): void {
    const requestId = ++this.requestId; this.clearMedia(); this.loading.set(true); this.error.set('');
    this.http.get(this.mediaEndpoint() + '/' + encodeURIComponent(item.name), {responseType: 'blob'}).subscribe({
      next: blob => {if (requestId !== this.requestId) return; this.mediaType.set(item.contentType); this.mediaUrl.set(URL.createObjectURL(blob)); this.loading.set(false);},
      error: () => {if (requestId !== this.requestId) return; this.error.set('نمایش فایل ناموفق بود.'); this.loading.set(false);}
    });
  }

  resumePlayback(event: Event): void {
    const video = event.target as HTMLVideoElement;
    const position = this.progress()[this.selected()!.id]?.positionSeconds ?? 0;
    if (position > 0 && position < video.duration) video.currentTime = position;
  }

  trackPlayback(event: Event): void {
    const position = Math.floor((event.target as HTMLVideoElement).currentTime);
    if (position - this.lastSavedPosition >= 15) this.persistProgress(position, false);
  }

  savePlayback(event: Event): void {
    const media = event.target as HTMLMediaElement;
    this.persistProgress(Math.floor(media.currentTime), false);
  }

  completePlayback(event: Event): void {
    const media = event.target as HTMLMediaElement;
    this.persistProgress(Math.floor(media.currentTime), true);
  }

  markCompleted(): void { this.persistProgress(this.progress()[this.selected()!.id]?.positionSeconds ?? 0, true); }

  ngOnDestroy(): void { ++this.requestId; this.clearMedia(); }

  private persistProgress(positionSeconds: number, completed: boolean): void {
    const lesson = this.selected(); const enrollmentId = this.enrollmentId();
    if (!lesson || !enrollmentId || this.sampleSelected() || this.progress()[lesson.id]?.completed) return;
    this.lastSavedPosition = Math.max(this.lastSavedPosition, positionSeconds);
    this.http.put<LessonProgress>('/api/v1/me/learning/enrollments/' + encodeURIComponent(enrollmentId) + '/progress',
      {lessonId: lesson.id, positionSeconds, completed}).subscribe({
        next: result => this.progress.update(current => ({...current, [result.lessonId]: result})),
        error: () => this.error.set('ذخیره پیشرفت درس انجام نشد؛ اتصال را بررسی کن.')
      });
  }

  private courseUrl(): string { return '/api/v1/me/courses/' + encodeURIComponent(this.courseId()) + '/lessons'; }
  private mediaEndpoint(): string { return this.courseUrl() + '/' + encodeURIComponent(this.selected()!.id) + '/media'; }
  private clearMedia(): void { if (this.mediaUrl()) URL.revokeObjectURL(this.mediaUrl()); this.mediaUrl.set(''); this.mediaType.set(''); }
}
