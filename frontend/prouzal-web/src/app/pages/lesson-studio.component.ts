import { Component, inject, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';
import { createLessonVideo } from './lesson-video';

@Component({
  selector: 'pz-lesson-studio',
  standalone: true,
  imports: [FormsModule, RouterLink],
  template: `
    <section class="studio" dir="rtl">
      <header><span class="eyebrow">یاد بده، بازی کن، یاد بگیر</span><h1>کارگاه آموزش من</h1><p>یک درس کوتاه بساز و با یک پرسش، دوستانت را به بازی دعوت کن.</p></header>
      @if (auth.hasRole('TEACHER')) { <p class="panel journey">برای تعریف مأموریت و بررسی درس‌های ارسالی از <a routerLink="/teacher/homework">کلاس‌ها و تکالیف من</a> استفاده کن.</p> }
      <section class="panel journey">
        <div class="journey-heading"><div><span class="eyebrow">مأموریت نمونه</span><h2>🌟 مسیر معلم کوچک</h2><p>اول مهارت‌ها را یاد بگیر، سپس یک درس برای دوستانت بساز.</p></div><strong class="points">{{points}} امتیاز</strong></div>
        <p class="note">این مسیر نمونه است و امتیاز مهارت‌های دانش‌آموز در حساب او ذخیره می‌شود.</p>
        @if (storageError) { <p class="error" role="alert">{{storageError}}</p> }
        <div class="skills">
          @for (skill of skills; track skill.id) {
            <article class="skill"><span>{{completed.includes(skill.id) ? '✅ یاد گرفتی' : '🃏 کارت مهارت'}}</span><h3>{{skill.title}}</h3><p>{{skill.tip}}</p><p><strong>{{skill.question}}</strong></p>
              @for (option of skill.options; track option) { <button type="button" class="answer" [disabled]="!auth.hasRole('LEARNER') || progressLoading || completed.includes(skill.id)" (click)="checkSkill(skill.id, option, skill.correct)">{{option}}</button> }
              @if (feedback[skill.id]) { <p role="status">{{feedback[skill.id]}}</p> }
            </article>
          }
        </div>
        <p><strong>مأموریت نهایی:</strong> وقتی هر چهار مهارت را یاد گرفتی، با کارگاه پایین یک درس و یک پرسش بساز و برای معلم تحویل بده تا ۲۰ امتیاز بگیری.</p>
        @if (completed.includes('lesson')) { <p role="status">🏅 مأموریت ساخت درس انجام شد!</p> }
      </section>
      <div class="layout">
        <form class="panel editor" (ngSubmit)="preview()">
          <h2>۱. درس خودت را بساز</h2>
          <div class="video-export"><h3>پروژه‌های من</h3><p class="note">برای نگهداری چند درس، هر پروژه را ذخیره کن. باز کردن پروژه جایگزین پیش‌نویس فعلی می‌شود؛ ابتدا تغییراتت را ذخیره کن.</p><select name="project" [(ngModel)]="projectId"><option value="">پروژه جدید</option>@for(project of projects;track project.id){<option [value]="project.id">{{project.title || 'بدون عنوان'}}</option>}</select> <button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="saveProject()">ذخیره پروژه</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy || !projectId" (click)="openProject()">باز کردن</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy || !projectId" (click)="deleteProject()">حذف پروژه</button></div>
          <div><button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="saveDraft()">ذخیره پیش‌نویس</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="loadDraft()">باز کردن پیش‌نویس</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="deleteDraft()">حذف پیش‌نویس</button><p class="note">هر حساب یک پیش‌نویس دارد؛ ذخیره دوباره متن و فایل‌های انتخاب‌شده را جایگزین می‌کند. عکس و صدا هر کدام حداکثر ۱۰ مگابایت هستند؛ ویدئوی ساخته‌شده با تکلیف ارسال می‌شود. حذف پیش‌نویس پروژه‌های ذخیره‌شده را حذف نمی‌کند.</p>@if(draftMessage){<p role="status">{{draftMessage}}</p>}@if(draftError){<p class="error" role="alert">{{draftError}}</p>}</div>
          <label>عنوان درس <input name="title" [(ngModel)]="title" (ngModelChange)="invalidateVideo()" maxlength="100" required placeholder="مثلاً سفر به دنیای کسرها"></label>
          <label>سناریوی آموزشی <textarea name="scenario" [(ngModel)]="scenario" (ngModelChange)="invalidateVideo()" maxlength="3000" required rows="5" placeholder="مثل یک معلم، موضوع را برای دوستانت توضیح بده..."></textarea></label>
          <div class="video-export"><h3>صحنه‌های دلخواه ویدئو</h3><p class="note">اختیاری: برای هر صحنه متن و زمان جداگانه تعیین کن. با فعال بودن صحنه‌ها، متن آنها در ویدئو استفاده می‌شود.</p>@for(scene of scenes;track $index;let index=$index){<label>متن صحنه {{index+1}} <textarea [name]="'sceneText'+index" [(ngModel)]="scene.text" (ngModelChange)="invalidateVideo()" maxlength="1000" rows="3"></textarea></label><label>زمان صحنه (۳ تا ۲۰ ثانیه) <input type="number" [name]="'sceneTime'+index" [(ngModel)]="scene.seconds" (ngModelChange)="invalidateVideo()" min="3" max="20"></label><button type="button" class="btn btn-quiet" (click)="removeScene(index)">حذف صحنه</button>}<button type="button" class="btn btn-quiet" [disabled]="scenes.length >= 20" (click)="addScene()">افزودن صحنه</button></div>
          <div class="uploads">
            <label>عکس معلم کوچک <input type="file" accept="image/png,image/jpeg" (change)="selectFile($event, 'image')"><small>اختیاری؛ PNG یا JPEG که اجازه استفاده از آن را داری.</small></label>
            @if(imageUrl){<button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="removeDraftMedia('image')">حذف عکس از پیش‌نویس</button>}
            <label>صدای درس <input type="file" accept="audio/*" (change)="selectFile($event, 'audio')"><small>اختیاری؛ فایل صدای ضبط‌شده یا آماده را انتخاب کن.</small></label>
            <div><button type="button" class="btn btn-quiet" [disabled]="recording || recordingBusy" (click)="startRecording()">ضبط صدا با میکروفون</button> @if(recording){<button type="button" class="btn btn-quiet" (click)="stopRecording()">پایان ضبط</button>} <button type="button" class="btn btn-quiet" (click)="speakScenario()">خواندن سناریو با صدای دستگاه</button><p class="note">صدای دستگاه فقط برای شنیدن پیش‌نمایش است و به ویدئو افزوده نمی‌شود. برای ویدئو صدای ضبط‌شده یا فایل انتخاب کن.</p>@if(recordingError){<p class="error" role="alert">{{recordingError}}</p>}</div>
            @if(audioUrl){<button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="removeDraftMedia('audio')">حذف صدا از پیش‌نویس</button>}
          </div>
          <div class="video-export"><h2>ساخت ویدئوی آموزشی</h2><p>متن به چند صحنه تقسیم می‌شود و عکس و صدای انتخابی در ویدئو قرار می‌گیرند. ساخت به اندازه زمان ویدئو طول می‌کشد؛ صفحه را باز نگه دار.</p>
            <label>حداقل زمان هر صحنه (۳ تا ۲۰ ثانیه)<input type="number" name="sceneSeconds" min="3" max="20" step="1" [(ngModel)]="sceneSeconds" (ngModelChange)="invalidateVideo()"></label>
            <button type="button" class="btn btn-primary" [disabled]="videoGenerating" (click)="generateVideo()">{{videoGenerating ? 'در حال ساخت ویدئو…' : 'ساخت ویدئوی WebM'}}</button>
            @if(videoGenerating){<button type="button" class="btn" (click)="cancelVideo()">لغو ساخت</button>}
            @if(videoError){<p class="error" role="alert">{{videoError}}</p>}
            @if(videoUrl){<p role="status">ویدئو آماده است.</p><video controls [src]="videoUrl"></video><a class="btn" [href]="videoUrl" download="lesson.webm">دریافت ویدئو</a>}
            @if(auth.hasRole('TEACHER')){<div><h3>انتشار برای کلاس</h3><label>کلاس <select name="teacherClass" [ngModel]="teacherClassId" (ngModelChange)="selectTeacherClass($event)"><option value="">انتخاب کلاس</option>@for(room of teacherClasses;track room.id){<option [value]="room.id">{{room.title}}</option>}</select></label><label>درس <select name="teacherCourse" [(ngModel)]="teacherCourseId"><option value="">انتخاب درس</option>@for(course of teacherCourses;track course.courseId){<option [value]="course.courseId">{{course.title}}</option>}</select></label><p class="note">ویدئو فقط برای دانش‌آموزان همین کلاس که به درس دسترسی دارند منتشر می‌شود.</p><label><input type="checkbox" name="teacherPermission" [(ngModel)]="teacherPermission"> تأیید می‌کنم اجازه لازم برای انتشار تصویر، صدا و محتوا را بررسی کرده‌ام.</label><button type="button" class="btn btn-primary" [disabled]="!teacherPermission || !videoBlob || !teacherClassId || !teacherCourseId || publishBusy" (click)="publishTeacherVideo()">انتشار ویدئو</button>@if(publishMessage){<p role="status">{{publishMessage}}</p>}@if(publishError){<p class="error" role="alert">{{publishError}}</p>}@for(video of teacherVideos;track video.id){<p>{{video.title}} <button type="button" class="btn btn-quiet" [disabled]="publishBusy" (click)="deleteTeacherVideo(video.id)">توقف انتشار</button></p>}</div>}
            <p class="note">صدا اختیاری و حداکثر دو دقیقه است. اگر صدا طولانی‌تر باشد، زمان صحنه‌ها به نسبت افزایش می‌یابد. این ویدئو از عکس ثابت استفاده می‌کند.</p>
          </div>
          <h2>۲. یک بازی کوتاه بساز</h2>
          <label>پرسش <input name="question" [(ngModel)]="question" (ngModelChange)="invalidateVideo()" maxlength="200" required placeholder="دوستت چه چیزی یاد گرفته است؟"></label>
          <label>پاسخ درست <input name="correct" [(ngModel)]="correct" (ngModelChange)="invalidatePreview()" maxlength="120" required></label>
          <label>پاسخ دیگر <input name="wrong" [(ngModel)]="wrong" (ngModelChange)="invalidatePreview()" maxlength="120" required></label>
          @for(extra of extraQuestions;track $index;let index=$index){<div class="video-export"><h3>پرسش {{index+2}}</h3><label>پرسش<input [name]="'extraQuestion'+index" [(ngModel)]="extra.question" (ngModelChange)="invalidatePreview()" maxlength="200"></label><label>پاسخ درست<input [name]="'extraCorrect'+index" [(ngModel)]="extra.correct" (ngModelChange)="invalidatePreview()" maxlength="120"></label><label>پاسخ دیگر<input [name]="'extraWrong'+index" [(ngModel)]="extra.wrong" (ngModelChange)="invalidatePreview()" maxlength="120"></label><button type="button" class="btn btn-quiet" (click)="removeQuestion(index)">حذف پرسش</button></div>}<button type="button" class="btn btn-quiet" [disabled]="extraQuestions.length>=4" (click)="addQuestion()">افزودن پرسش</button>
          @if (error) { <p class="error" role="alert">{{error}}</p> }
          <button class="btn btn-primary" type="submit">ساخت پیش‌نمایش</button>
          <p class="note">برای نگهداری متن، عکس و صدا از دکمه ذخیره پیش‌نویس استفاده کن. متن و ویدئو را می‌توانی برای بررسی معلم به یک تکلیف تحویل بدهی.</p>
        </form>
        <section class="panel preview" aria-live="polite">
          @if (lesson) {
            <span class="eyebrow">پیش‌نمایش درس</span><h2>{{lesson.title}}</h2>
            @if (imageUrl) { <img [src]="imageUrl" alt="عکس انتخاب‌شده برای درس"> } @else { <div class="avatar" aria-hidden="true">✦</div> }
            <p class="scenario">{{lesson.scenario}}</p>
            @if (audioUrl) { <audio controls [src]="audioUrl">مرورگر شما پخش صدا را پشتیبانی نمی‌کند.</audio> }
            <div class="quiz"><h3>حالا نوبت بازی است! {{quizIndex+1}} / {{lesson.quiz.length}}</h3><p>{{lesson.quiz[quizIndex].question}}</p>
              @for (option of lesson.quiz[quizIndex].options; track $index) { <button type="button" class="answer" [disabled]="answered" (click)="answer(option)">{{option}}</button> }
              @if (answered) { <p role="status">{{isCorrect ? 'آفرین! پاسخ درست است 🌟' : 'دوباره تمرین کن! پاسخ درست: ' + lesson.quiz[quizIndex].correct}}</p><button type="button" class="btn" (click)="answered = false">تلاش دوباره</button>@if(quizIndex+1<lesson.quiz.length){<button type="button" class="btn" (click)="nextQuestion()">پرسش بعدی</button>}@else{<button type="button" class="btn" (click)="restartQuiz()">بازی دوباره</button>} }
            </div>
            <div class="submission">
              <h3>تحویل درس به معلم</h3>
              <p>ابتدا متن درس و پرسش را تحویل بده. سپس می‌توانی ویدئوی ساخته‌شده را به همان تکلیف پیوست کنی.</p>
              <label>دوره <select [disabled]="submitting" [ngModel]="courseId" (ngModelChange)="selectCourse($event)"><option value="">انتخاب دوره</option>@for (course of courses; track course.id) { <option [value]="course.id">{{course.title}}</option> }</select></label>
              @if (courseId) { <label>تکلیف <select [disabled]="submitting" [(ngModel)]="homeworkId"><option value="">انتخاب تکلیف</option>@for (item of homework; track item.id) { <option [value]="item.id">{{item.title}}{{item.answer ? ' (پاسخ ثبت شده)' : ''}}</option> }</select></label> }
              @if (submitError) { <p class="error" role="alert">{{submitError}}</p> }
              @if (submitMessage) { <p role="status">{{submitMessage}}</p> }
              <button type="button" class="btn btn-primary" [disabled]="submitting || !homeworkId" (click)="submitLesson()">تحویل متن درس</button>
              @if(videoBlob && homeworkId && hasSubmittedHomework()){<button type="button" class="btn btn-quiet" [disabled]="submitting" (click)="uploadVideo()">ارسال ویدئو به معلم</button><p class="note">حداکثر حجم ۱۰ مگابایت؛ ارسال ویدئو پیوست قبلی را جایگزین می‌کند و در صورت وجود ارزیابی یا انتشار، آن‌ها را لغو می‌کند تا معلم دوباره بررسی کند.</p>}
              <p class="note">برای حفظ پاسخ و ارزیابی قبلی، از اینجا فقط می‌توانی تکلیفی را انتخاب کنی که هنوز پاسخی ندارد. وضعیت و بازخورد را در <a routerLink="/homework">تکلیف‌ها</a> ببین.</p>
            </div>
          } @else { <div class="empty"><span aria-hidden="true">✦</span><h2>درس تو اینجا دیده می‌شود</h2><p>فرم را کامل کن و دکمه ساخت پیش‌نمایش را بزن.</p></div> }
        </section>
      </div>
    </section>
  `,
  styles: [`
    .studio{max-width:1200px;margin:auto}.studio header{margin-bottom:1.5rem}.studio h1{margin:.4rem 0}.eyebrow{color:#6557d9;font-weight:700}.journey{padding:1.5rem;margin-bottom:1.25rem}.journey-heading{display:flex;justify-content:space-between;gap:1rem;align-items:center}.points{background:#eeeaff;color:#5144ac;border-radius:2rem;padding:.6rem 1rem;white-space:nowrap}.skills{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,220px),1fr));gap:.75rem}.skill{border:1px solid #ded9f5;border-radius:1rem;padding:1rem}.skill span{color:#6557d9}.layout{display:grid;grid-template-columns:1fr 1fr;gap:1.25rem;align-items:start}.editor,.preview{padding:1.5rem}.editor label{display:block;font-weight:600;margin:1rem 0}.editor input:not([type=file]),textarea{display:block;width:100%;margin-top:.4rem;padding:.7rem;border:1px solid #cbd0df;border-radius:.6rem;font:inherit;box-sizing:border-box}.editor input[type=file]{display:block;width:100%;margin-top:.5rem;font:inherit}.editor small,.note{display:block;font-size:.85rem;font-weight:400;color:#687086;margin-top:.5rem}.uploads{display:grid;gap:.5rem}.video-export{margin:1.5rem 0;padding:1rem;border:1px solid #ded9f5;border-radius:1rem}.video-export video{display:block;width:100%;margin:1rem 0}.preview{text-align:center;min-height:360px}.preview img,.avatar{width:150px;height:150px;object-fit:cover;border-radius:50%;margin:1rem auto}.avatar,.empty span{display:grid;place-items:center;background:#eeeaff;color:#6557d9;font-size:4rem}.scenario{white-space:pre-wrap;line-height:1.9}.preview audio{max-width:100%}.quiz,.submission{margin-top:1.5rem;padding:1rem;background:#f4f2ff;border-radius:1rem;color:#26233e}.submission label{display:block;margin:.7rem 0}.submission select{max-width:100%;padding:.5rem;font:inherit}.answer{display:block;width:100%;padding:.75rem;margin:.5rem 0;border:1px solid #d5cffa;border-radius:.6rem;background:white;color:#26233e;cursor:pointer}.answer:disabled{cursor:default;opacity:.7}.empty{padding:3rem 0}.empty span{width:90px;height:90px;border-radius:50%;margin:auto}.error{color:#b42318}@media(max-width:800px){.layout{grid-template-columns:1fr}}
  `]
})
export class LessonStudioComponent implements OnDestroy {
  readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  courses: { id: string; title: string }[] = []; homework: { id: string; title: string; answer: string | null }[] = [];
  courseId = ''; homeworkId = ''; submitting = false; submitError = ''; submitMessage = '';
  readonly skills = [
    { id: 'goal', title: 'هدف درس', tip: 'پیش از آموزش مشخص کن دوستت در پایان چه چیزی یاد می‌گیرد.', question: 'اولین قدم برای ساخت درس چیست؟', options: ['مشخص کردن هدف', 'انتخاب رنگ صفحه'], correct: 'مشخص کردن هدف' },
    { id: 'simple', title: 'توضیح ساده', tip: 'از جمله‌های کوتاه و واژه‌های آشنا استفاده کن.', question: 'کدام توضیح به یادگیری کمک می‌کند؟', options: ['جمله کوتاه و روشن', 'جمله طولانی و پیچیده'], correct: 'جمله کوتاه و روشن' },
    { id: 'example', title: 'مثال زدن', tip: 'با یک مثال آشنا نشان بده موضوع در زندگی چگونه به کار می‌رود.', question: 'برای توضیح جمع چه کمکی می‌توان کرد؟', options: ['شمردن چند سیب', 'عوض کردن موضوع'], correct: 'شمردن چند سیب' },
    { id: 'question', title: 'پرسیدن و تشویق', tip: 'در پایان یک پرسش بپرس و به دوستت فرصت دوباره بده.', question: 'اگر دوستت اشتباه جواب داد چه کار می‌کنی؟', options: ['او را تشویق به تلاش دوباره می‌کنم', 'او را مسخره می‌کنم'], correct: 'او را تشویق به تلاش دوباره می‌کنم' }
  ];
  completed: string[] = []; feedback: Record<string, string> = {}; storageError = ''; progressLoading = false;
  points = 0;
  constructor() {
    if (this.auth.hasRole('LEARNER')) void this.loadProgress();
    else this.storageError = 'ثبت امتیاز این مسیر برای حساب دانش‌آموز فعال است.';
    if (this.auth.hasRole('LEARNER')) void this.loadCourses();
    void this.listProjects();
    if (this.auth.hasRole('TEACHER')) void this.loadTeacherClasses();
  }
  async loadCourses(): Promise<void> {
    try {
      const result = await firstValueFrom(this.http.get<{ items: { courseId: string; status: string }[] }>('/api/v1/me/learning/enrollments', { params: { size: 100 } }));
      this.courses = result.items.filter(item => item.status !== 'CANCELLED').map(item => ({ id: item.courseId, title: 'دوره ' + item.courseId }));
    } catch { this.submitError = 'دریافت دوره‌ها ناموفق بود؛ اتصال خود را بررسی کن.'; }
  }
  async selectCourse(id: string): Promise<void> {
    this.courseId = id; this.homeworkId = ''; this.homework = []; this.submitError = ''; this.submitMessage = '';
    if (!id) return;
    try {
      const items = await firstValueFrom(this.http.get<{ id: string; title: string; answer: string | null }[]>('/api/v1/me/courses/' + encodeURIComponent(id) + '/homework'));
      if (this.courseId === id) this.homework = items;
    } catch { if (this.courseId === id) this.submitError = 'دریافت تکلیف‌ها ناموفق بود.'; }
  }
  async submitLesson(): Promise<void> {
    if (!this.lesson || !this.courseId || !this.homeworkId || this.submitting) return;
    if (this.homework.find(item => item.id === this.homeworkId)?.answer) { this.submitError = 'برای جلوگیری از حذف پاسخ و ارزیابی قبلی، یک تکلیف بدون پاسخ انتخاب کن.'; return; }
    const answer = ['عنوان: ' + this.lesson.title, 'سناریو: ' + this.lesson.scenario, 'پرسش: ' + this.lesson.question, 'پاسخ درست: ' + this.lesson.correct, 'گزینه دیگر: ' + this.lesson.options.find(option => option !== this.lesson?.correct), ...(this.lesson.extraQuestions.length ? ['پرسش‌های بیشتر: '+JSON.stringify(this.lesson.extraQuestions)] : [])].join('\n\n');
    if (answer.length > 4000) { this.submitError = 'متن درس برای تحویل بیش از حد طولانی است؛ آن را کوتاه‌تر کن.'; return; }
    this.submitting = true; this.submitError = ''; this.submitMessage = '';
    try {
      await firstValueFrom(this.http.post('/api/v1/me/courses/' + encodeURIComponent(this.courseId) + '/homework/' + encodeURIComponent(this.homeworkId) + '/studio-submission', { title: this.lesson.title, scenario: this.lesson.scenario, question: this.lesson.question, correct: this.lesson.correct, wrong: this.lesson.options.find(option => option !== this.lesson?.correct), extraQuestions:this.lesson.extraQuestions }));
      this.homework = this.homework.map(item => item.id === this.homeworkId ? { ...item, answer } : item);
      this.submitMessage = 'متن درس برای بررسی معلم تحویل داده شد.';
      if (this.auth.hasRole('LEARNER')) await this.loadProgress();
    } catch { this.submitError = 'تحویل درس ناموفق بود؛ دوباره تلاش کن.'; }
    finally { this.submitting = false; }
  }
  private async loadProgress(): Promise<void> {
    this.progressLoading = true;
    try { const progress = await firstValueFrom(this.http.get<{ completed: string[]; points:number }>('/api/v1/me/teacher-journey')); this.completed = progress.completed; this.points = progress.points; }
    catch { this.storageError = 'دریافت امتیازها ناموفق بود؛ صفحه را دوباره بارگذاری کن.'; }
    finally { this.progressLoading = false; }
  }
  async checkSkill(id: string, option: string, correct: string): Promise<void> {
    if (option !== correct) { this.feedback[id] = 'یک بار دیگر کارت را بخوان و دوباره تلاش کن.'; return; }
    this.progressLoading = true;
    try {
      const progress = await firstValueFrom(this.http.post<{ completed: string[]; points:number }>('/api/v1/me/teacher-journey/skills/' + encodeURIComponent(id), { answer: option })); this.completed = progress.completed; this.points = progress.points;
      this.feedback[id] = 'آفرین! ۱۰ امتیاز گرفتی.'; this.storageError = '';
    } catch { this.storageError = 'ثبت امتیاز ناموفق بود؛ دوباره تلاش کن.'; }
    finally { this.progressLoading = false; }
  }
  title = ''; scenario = ''; question = ''; correct = ''; wrong = ''; error = '';
  videoGenerating = false; videoError = ''; videoUrl = ''; videoBlob?: Blob; sceneSeconds = 5; private videoAbort?: AbortController;
  draftBusy = false; draftMessage = ''; draftError = '';
  projects: {id:string; title:string|null}[] = []; projectId = '';
  scenes: {text:string; seconds:number}[] = [];
  extraQuestions: {question:string;correct:string;wrong:string}[] = []; quizIndex=0;
  recording = false; recordingBusy = false; recordingError = ''; private microphone?: MediaStream; private voiceRecorder?: MediaRecorder; private recordingTimer?: number;
  teacherClasses: {id:string;title:string}[] = []; teacherCourses: {courseId:string;title:string}[] = [];
  teacherVideos: {id:string;title:string}[] = []; teacherClassId = ''; teacherCourseId = ''; teacherPermission=false; publishBusy = false; publishMessage = ''; publishError = '';
  imageUrl = ''; audioUrl = ''; imageFile?: File; audioFile?: File; answered = false; isCorrect = false;
  lesson: { title: string; scenario: string; question: string; correct: string; options: string[]; extraQuestions:{question:string;correct:string;wrong:string}[]; quiz:{question:string;correct:string;options:string[]}[] } | null = null;

  addQuestion():void {this.extraQuestions.push({question:'',correct:'',wrong:''});this.invalidatePreview();}
  removeQuestion(index:number):void {this.extraQuestions.splice(index,1);this.invalidatePreview();}
  nextQuestion():void {if(this.lesson && this.quizIndex+1<this.lesson.quiz.length){this.quizIndex++;this.answered=false;}}
  restartQuiz():void {this.quizIndex=0;this.answered=false;}

  async startRecording():Promise<void> {
    if(this.recording || this.recordingBusy)return;
    this.recordingBusy=true;this.recordingError='';
    try {
      if(!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder==='undefined')throw new Error('ضبط صدا در این مرورگر پشتیبانی نمی‌شود.');
      const stream=await navigator.mediaDevices.getUserMedia({audio:true});this.microphone=stream;
      const mimeType=['audio/webm','audio/ogg','audio/mp4'].find(type=>MediaRecorder.isTypeSupported(type));
      if(!mimeType){stream.getTracks().forEach(track=>track.stop());this.microphone=undefined;throw new Error('قالب ضبط صدای سازگار در این مرورگر موجود نیست.');}
      const recorder=new MediaRecorder(stream,{mimeType});this.voiceRecorder=recorder;const chunks:Blob[]=[];
      recorder.ondataavailable=event=>{if(event.data.size)chunks.push(event.data);};
      recorder.onerror=()=>{this.recordingError='ضبط صدا ناموفق بود.';this.stopRecording();};
      recorder.onstop=()=>{stream.getTracks().forEach(track=>track.stop());if(this.microphone===stream)this.microphone=undefined;this.recording=false;this.voiceRecorder=undefined;if(this.recordingTimer!==undefined)clearTimeout(this.recordingTimer);if(chunks.length){const blob=new Blob(chunks,{type:mimeType});if(blob.size<=10*1024*1024){if(this.audioUrl)URL.revokeObjectURL(this.audioUrl);this.audioFile=new File([blob],'voice.'+(mimeType==='audio/ogg'?'ogg':mimeType==='audio/mp4'?'m4a':'webm'),{type:mimeType});this.audioUrl=URL.createObjectURL(this.audioFile);this.invalidateVideo();}else this.recordingError='حجم صدای ضبط‌شده بیش از ۱۰ مگابایت است.';}};
      recorder.start();this.recording=true;this.recordingTimer=window.setTimeout(()=>this.stopRecording(),120000);
    } catch(error) { this.recordingError=error instanceof Error ? error.message : 'دسترسی به میکروفون ممکن نشد.'; }
    finally { this.recordingBusy=false; }
  }
  stopRecording():void { if(this.voiceRecorder?.state==='recording')this.voiceRecorder.stop();else{this.microphone?.getTracks().forEach(track=>track.stop());this.microphone=undefined;this.recording=false;} }
  speakScenario():void { if(!('speechSynthesis' in window)){this.recordingError='خواندن متن در این مرورگر پشتیبانی نمی‌شود.';return;}if(!this.scenario.trim()){this.recordingError='ابتدا سناریو را وارد کن.';return;}speechSynthesis.cancel();const utterance=new SpeechSynthesisUtterance(this.scenario);utterance.lang='fa-IR';speechSynthesis.speak(utterance); }
  invalidatePreview():void { this.lesson=null;this.answered=false; }

  async loadTeacherClasses():Promise<void> { try { this.teacherClasses = await firstValueFrom(this.http.get<{id:string;title:string}[]>('/api/v1/teacher/classes')); } catch { this.publishError = 'دریافت کلاس‌ها ناموفق بود.'; } }
  async selectTeacherClass(id:string):Promise<void> { this.teacherClassId=id; this.teacherCourseId=''; this.teacherCourses=[]; this.teacherVideos=[]; this.publishError=''; if(!id)return; try { const [courses,videos] = await Promise.all([firstValueFrom(this.http.get<{courseId:string;title:string}[]>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/courses')), firstValueFrom(this.http.get<{id:string;title:string}[]>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/studio-videos'))]); if(this.teacherClassId===id){this.teacherCourses=courses;this.teacherVideos=videos;} } catch { if(this.teacherClassId===id)this.publishError='دریافت درس‌ها یا ویدئوها ناموفق بود.'; } }
  async publishTeacherVideo():Promise<void> { if(!this.videoBlob || !this.teacherClassId || !this.teacherCourseId || !this.teacherPermission || this.publishBusy)return; if(this.videoBlob.size>10*1024*1024){this.publishError='حجم ویدئو باید حداکثر ۱۰ مگابایت باشد.';return;} this.publishBusy=true;this.publishError='';this.publishMessage=''; const room=this.teacherClassId; try { const data=new FormData();data.append('courseId',this.teacherCourseId);data.append('title',this.title.trim());data.append('scenario',this.scenario.trim());data.append('permissionConfirmed','true');data.append('file',this.videoBlob,'lesson.webm');await firstValueFrom(this.http.post('/api/v1/teacher/classes/'+encodeURIComponent(room)+'/studio-videos',data));this.teacherPermission=false;this.publishMessage='ویدئو برای کلاس منتشر شد.';await this.selectTeacherClass(room); } catch {this.publishError='انتشار ویدئو ناموفق بود.';} finally {this.publishBusy=false;} }
  async deleteTeacherVideo(id:string):Promise<void> {if(!this.teacherClassId || !confirm('انتشار این ویدئو متوقف شود؟'))return;this.publishBusy=true;this.publishError='';try{await firstValueFrom(this.http.delete('/api/v1/teacher/classes/'+encodeURIComponent(this.teacherClassId)+'/studio-videos/'+encodeURIComponent(id)));this.teacherVideos=this.teacherVideos.filter(video=>video.id!==id);this.publishMessage='انتشار ویدئو متوقف شد.';}catch{this.publishError='توقف انتشار ناموفق بود.';}finally{this.publishBusy=false;}}

  addScene(): void { this.scenes.push({text: this.scenes.length ? '' : this.scenario, seconds: this.sceneSeconds}); this.invalidateVideo(); }
  removeScene(index:number): void { this.scenes.splice(index, 1); this.invalidateVideo(); }
  async listProjects(): Promise<void> { try { this.projects = await firstValueFrom(this.http.get<{id:string;title:string|null}[]>('/api/v1/me/lesson-studio/projects')); } catch { this.draftError = 'دریافت پروژه‌ها ناموفق بود.'; } }
  async saveProject(): Promise<void> {
    if (this.scenes.some(scene => scene.text.length > 1000 || !Number.isInteger(scene.seconds) || scene.seconds < 3 || scene.seconds > 20)) { this.draftError = 'زمان هر صحنه باید بین ۳ و ۲۰ ثانیه باشد.'; return; }
    await this.saveDraft(); if (this.draftError) return;
    this.draftBusy = true; this.draftError = ''; this.draftMessage = '';
    const id = this.projectId || crypto.randomUUID();
    try { await firstValueFrom(this.http.put('/api/v1/me/lesson-studio/projects/'+encodeURIComponent(id), {scenes: JSON.stringify(this.scenes)})); this.projectId = id; await this.listProjects(); if (!this.draftError) this.draftMessage = 'پروژه، صحنه‌ها و فایل‌ها ذخیره شدند.'; }
    catch { this.draftError = 'ذخیره پروژه ناموفق بود؛ پیش‌نویس ممکن است ذخیره شده باشد.'; }
    finally { this.draftBusy = false; }
  }
  async openProject(): Promise<void> {
    if (!this.projectId) return; this.draftBusy = true; this.draftError = '';
    try { const result = await firstValueFrom(this.http.post<{scenes:string}>('/api/v1/me/lesson-studio/projects/'+encodeURIComponent(this.projectId)+'/open', {})); const parsed: unknown = JSON.parse(result.scenes); if (!Array.isArray(parsed) || parsed.length > 20 || parsed.some(scene => typeof scene?.text !== 'string' || !Number.isInteger(scene?.seconds) || scene.seconds < 3 || scene.seconds > 20)) throw new Error('invalid scenes'); this.scenes = parsed; await this.loadDraft(); }
    catch { this.draftError = 'باز کردن پروژه ناموفق بود.'; }
    finally { this.draftBusy = false; }
  }
  async deleteProject(): Promise<void> { if (!this.projectId || !confirm('این پروژه ذخیره‌شده حذف شود؟')) return; this.draftBusy = true; this.draftError = ''; try { await firstValueFrom(this.http.delete('/api/v1/me/lesson-studio/projects/'+encodeURIComponent(this.projectId))); this.projectId = ''; await this.listProjects(); if (!this.draftError) this.draftMessage = 'پروژه حذف شد.'; } catch { this.draftError = 'حذف پروژه ناموفق بود.'; } finally { this.draftBusy = false; } }

  selectFile(event: Event, kind: 'image' | 'audio'): void {
    this.invalidateVideo();
    const file = (event.target as HTMLInputElement).files?.[0];
    const previous = kind === 'image' ? this.imageUrl : this.audioUrl;
    if (previous) URL.revokeObjectURL(previous);
    const url = file ? URL.createObjectURL(file) : '';
    if (kind === 'image') { this.imageUrl = url; this.imageFile = file; } else { this.audioUrl = url; this.audioFile = file; }
    (event.target as HTMLInputElement).value = '';
  }

  preview(): void {
    const [title, scenario, question, correct, wrong] = [this.title, this.scenario, this.question, this.correct, this.wrong].map(value => value.trim());
    if (!title || !scenario || !question || !correct || !wrong) { this.error = 'لطفاً همه بخش‌های درس و بازی را کامل کن.'; return; }
    if (correct === wrong || this.extraQuestions.some(item=>!item.question.trim()||!item.correct.trim()||!item.wrong.trim()||item.correct.trim()===item.wrong.trim())) { this.error = 'همه پرسش‌ها و پاسخ‌های متفاوت را کامل کن.'; return; }
    this.error = ''; this.answered = false;
    const extras=this.extraQuestions.map(item=>({question:item.question.trim(),correct:item.correct.trim(),wrong:item.wrong.trim()}));
    const quiz=[{question,correct,wrong},...extras].map(item=>({question:item.question,correct:item.correct,options:Math.random()<.5?[item.correct,item.wrong]:[item.wrong,item.correct]}));
    this.quizIndex=0;this.lesson = { title, scenario, question, correct, options: quiz[0].options, extraQuestions:extras, quiz };
  }

  answer(option: string): void { this.isCorrect = option === this.lesson?.quiz[this.quizIndex].correct; this.answered = true; }
  async saveDraft(): Promise<void> {
    if (!Number.isInteger(this.sceneSeconds) || this.sceneSeconds < 3 || this.sceneSeconds > 20) { this.draftError = 'زمان هر صحنه باید بین ۳ و ۲۰ ثانیه باشد.'; return; }
    if ([this.imageFile, this.audioFile].some(file => file && (file.size === 0 || file.size > 10 * 1024 * 1024))) { this.draftError = 'حجم هر فایل باید بیشتر از صفر و حداکثر ۱۰ مگابایت باشد.'; return; }
    this.draftBusy = true; this.draftMessage = ''; this.draftError = '';
    try {
      const data = new FormData();
      data.append('draft', JSON.stringify({ title: this.title, scenario: this.scenario, question: this.question, correct: this.correct, wrong: this.wrong, sceneSeconds: this.sceneSeconds, scenes: JSON.stringify(this.scenes),extraQuiz:JSON.stringify(this.extraQuestions) }));
      if(this.imageFile)data.append('image',this.imageFile,this.imageFile.name);
      if(this.audioFile)data.append('audio',this.audioFile,this.audioFile.name);
      await firstValueFrom(this.http.put('/api/v1/me/lesson-studio/draft/bundle',data));
      this.draftMessage = 'پیش‌نویس و فایل‌های انتخاب‌شده در حساب شما ذخیره شدند.';
    } catch { this.draftError = 'ذخیره پیش‌نویس ناموفق بود؛ فرمت و حجم فایل‌ها را بررسی کن.'; }
    finally { this.draftBusy = false; }
  }
  async loadDraft(): Promise<void> {
    this.draftBusy = true; this.draftMessage = ''; this.draftError = '';
    try {
      const draft = await firstValueFrom(this.http.get<{title:string|null;scenario:string|null;question:string|null;correct:string|null;wrong:string|null;sceneSeconds:number;scenes:string|null;extraQuiz:string|null}>('/api/v1/me/lesson-studio/draft'));
      const [image, audio] = await Promise.all([this.readDraftMedia('image'), this.readDraftMedia('audio')]);
      const scenes: unknown = JSON.parse(draft.scenes || '[]');
      if (!Array.isArray(scenes) || scenes.length > 20 || scenes.some(scene => typeof scene?.text !== 'string' || scene.text.length > 1000 || !Number.isInteger(scene?.seconds) || scene.seconds < 3 || scene.seconds > 20)) throw new Error('invalid scenes');
      const extra:unknown=JSON.parse(draft.extraQuiz||'[]');
      if(!Array.isArray(extra)||extra.length>4||extra.some(item=>typeof item?.question!=='string'||typeof item?.correct!=='string'||typeof item?.wrong!=='string'||item.question.length>200||item.correct.length>120||item.wrong.length>120))throw new Error('invalid quiz');
      this.title = draft.title ?? ''; this.scenario = draft.scenario ?? ''; this.question = draft.question ?? ''; this.correct = draft.correct ?? ''; this.wrong = draft.wrong ?? ''; this.sceneSeconds = draft.sceneSeconds;
      this.scenes = scenes;
      this.extraQuestions=extra;
      this.invalidateVideo();
      this.lesson = null; this.draftMessage = 'پیش‌نویس باز شد.';
      if (this.imageUrl) URL.revokeObjectURL(this.imageUrl); if (this.audioUrl) URL.revokeObjectURL(this.audioUrl);
      this.imageFile = image ? new File([image], 'image', {type:image.type}) : undefined; this.audioFile = audio ? new File([audio], 'audio', {type:audio.type}) : undefined;
      this.imageUrl = image ? URL.createObjectURL(image) : ''; this.audioUrl = audio ? URL.createObjectURL(audio) : '';
    } catch { this.draftError = 'پیش‌نویسی پیدا نشد یا دریافت آن ناموفق بود.'; }
    finally { this.draftBusy = false; }
  }
  async deleteDraft():Promise<void>{if(!confirm('پیش‌نویس و فایل‌های آن حذف شود؟ پروژه‌های ذخیره‌شده باقی می‌مانند.'))return;this.draftBusy=true;this.draftError='';try{await firstValueFrom(this.http.delete('/api/v1/me/lesson-studio/draft'));this.title='';this.scenario='';this.question='';this.correct='';this.wrong='';this.scenes=[];this.extraQuestions=[];this.sceneSeconds=5;this.invalidateVideo();if(this.imageUrl)URL.revokeObjectURL(this.imageUrl);if(this.audioUrl)URL.revokeObjectURL(this.audioUrl);this.imageUrl='';this.audioUrl='';this.imageFile=undefined;this.audioFile=undefined;this.draftMessage='پیش‌نویس حذف شد.';}catch{this.draftError='حذف پیش‌نویس ناموفق بود.';}finally{this.draftBusy=false;}}
  private async readDraftMedia(kind: 'image' | 'audio'): Promise<Blob | undefined> {
    try { return await firstValueFrom(this.http.get('/api/v1/me/lesson-studio/draft/media/' + kind, {responseType:'blob'})); }
    catch (error) { if (error instanceof HttpErrorResponse && error.status === 404) return undefined; throw error; }
  }
  async removeDraftMedia(kind: 'image' | 'audio'): Promise<void> {
    this.draftBusy = true; this.draftMessage = ''; this.draftError = '';
    try {
      await firstValueFrom(this.http.delete('/api/v1/me/lesson-studio/draft/media/' + kind)); this.invalidateVideo();
      if (kind === 'image') { if (this.imageUrl) URL.revokeObjectURL(this.imageUrl); this.imageUrl = ''; this.imageFile = undefined; }
      else { if (this.audioUrl) URL.revokeObjectURL(this.audioUrl); this.audioUrl = ''; this.audioFile = undefined; }
      this.draftMessage = 'فایل از پیش‌نویس حذف شد.';
    } catch { this.draftError = 'حذف فایل از پیش‌نویس ناموفق بود.'; }
    finally { this.draftBusy = false; }
  }
  async generateVideo(): Promise<void> {
    if (this.videoGenerating) return;
    const title = this.title.trim(), scenario = this.scenario.trim();
    if (!title || !scenario) { this.videoError = 'برای ساخت ویدئو عنوان و سناریو را وارد کن.'; return; }
    if (!Number.isInteger(this.sceneSeconds) || this.sceneSeconds < 3 || this.sceneSeconds > 20) { this.videoError = 'زمان هر صحنه باید عددی بین ۳ و ۲۰ ثانیه باشد.'; return; }
    if (this.scenes.some(scene => !scene.text.trim() || !Number.isInteger(scene.seconds) || scene.seconds < 3 || scene.seconds > 20)) { this.videoError = 'متن و زمان ۳ تا ۲۰ ثانیه‌ای هر صحنه را کامل کن.'; return; }
    this.videoError = ''; this.videoGenerating = true;
    if (this.videoUrl) { URL.revokeObjectURL(this.videoUrl); this.videoUrl = ''; } this.videoBlob = undefined;
    const controller = new AbortController(); this.videoAbort = controller;
    try {
      const video = await createLessonVideo({ title, scenario, question: this.question.trim(), imageUrl: this.imageUrl, audioUrl: this.audioUrl, secondsPerScene: this.sceneSeconds, scenes: this.scenes }, controller.signal);
      if (!controller.signal.aborted) { this.videoBlob = video; this.videoUrl = URL.createObjectURL(video); }
    } catch (error) {
      if (!controller.signal.aborted) this.videoError = error instanceof Error ? error.message : 'ساخت ویدئو ناموفق بود.';
    } finally { this.videoGenerating = false; if (this.videoAbort === controller) this.videoAbort = undefined; }
  }
  hasSubmittedHomework(): boolean { return !!this.homework.find(item => item.id === this.homeworkId)?.answer; }
  async uploadVideo(): Promise<void> {
    if (!this.videoBlob || !this.courseId || !this.homeworkId || this.submitting || !this.hasSubmittedHomework()) return;
    if (this.videoBlob.size === 0 || this.videoBlob.size > 10 * 1024 * 1024) { this.submitError = 'حجم ویدئو برای ارسال باید حداکثر ۱۰ مگابایت باشد؛ ویدئوی کوتاه‌تری بساز.'; return; }
    this.submitting = true; this.submitError = ''; this.submitMessage = '';
    try {
      const data = new FormData(); data.append('file', this.videoBlob, 'lesson.webm');
      await firstValueFrom(this.http.post('/api/v1/me/courses/' + encodeURIComponent(this.courseId) + '/homework/' + encodeURIComponent(this.homeworkId) + '/attachment', data));
      this.submitMessage = 'ویدئو به تکلیف پیوست شد و آماده بررسی معلم است.';
    } catch { this.submitError = 'ارسال ویدئو ناموفق بود؛ دوباره تلاش کن.'; }
    finally { this.submitting = false; }
  }
  cancelVideo(): void { this.videoAbort?.abort(); }
  invalidateVideo(): void { this.teacherPermission=false; this.invalidatePreview(); this.cancelVideo(); if (this.videoUrl) URL.revokeObjectURL(this.videoUrl); this.videoUrl = ''; this.videoBlob = undefined; }
  ngOnDestroy(): void { this.cancelVideo(); if(this.voiceRecorder){this.voiceRecorder.onstop=null;this.stopRecording();}this.microphone?.getTracks().forEach(track=>track.stop());if(this.recordingTimer!==undefined)clearTimeout(this.recordingTimer);if('speechSynthesis' in window)speechSynthesis.cancel(); if (this.imageUrl) URL.revokeObjectURL(this.imageUrl); if (this.audioUrl) URL.revokeObjectURL(this.audioUrl); if (this.videoUrl) URL.revokeObjectURL(this.videoUrl); }
}
