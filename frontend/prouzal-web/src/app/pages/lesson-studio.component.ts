import { Component, inject, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { firstValueFrom, fromEvent, takeUntil } from 'rxjs';
import { AuthService } from '../core/auth.service';
import { createLessonImage, createLessonVideo } from './lesson-video';
import { dialogueSpeech, extractStoryboard, splitDialogueScene, StoryboardScene, suggestedVoice } from './pdf-storyboard';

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
            <div class="video-export"><h3>صحنه‌های داستان آموزشی</h3><label>فایل PDF <input type="file" accept="application/pdf,.pdf" [disabled]="pdfBusy || videoGenerating" (change)="importPdf($event)"></label><p class="note">حداکثر ۱۰ صفحه و ۱۰ مگابایت. فایل سناریودار به صحنه‌های قابل ویرایش تقسیم می‌شود. متن را حتماً با PDF تطبیق بده؛ فایل تصویری به متن تبدیل نمی‌شود. بعد از باز کردن پروژه باید PDF و تصاویر صحنه‌ها را دوباره انتخاب کنی.</p>@if(pdfBusy){<p role="status">در حال آماده‌سازی صفحات…</p>}@if(pdfMessage){<p role="status">{{pdfMessage}}</p>}@if(pdfError){<p class="error" role="alert">{{pdfError}}</p>}
              @if(pdfPages.length){<label>شیوه ساخت <select name="pdfMode" [(ngModel)]="pdfMode" (ngModelChange)="invalidateVideo()"><option value="pages">نمایش صفحه‌های PDF</option>@if(storyScenes.length){<option value="story">صحنه‌های سناریو</option>}</select></label>}
              @if(pdfMode === 'pages'){@for(page of pdfPages;track $index;let index=$index){<div class="pdf-slide"><h4>صفحه {{index+1}}</h4><img [src]="page.image" [alt]="'پیش‌نمایش صفحه '+(index+1)"><label>متن کوتاه روی ویدئو <textarea [name]="'pdfCaption'+index" [(ngModel)]="page.caption" (ngModelChange)="invalidateVideo()" maxlength="160" rows="3"></textarea></label><label>زمان نسبی صفحه (۳ تا ۱۲۰ ثانیه) <input type="number" [name]="'pdfSeconds'+index" [(ngModel)]="page.seconds" (ngModelChange)="invalidateVideo()" min="3" max="120"></label></div>}}
              @if(pdfMode === 'story'){@for(scene of storyScenes;track $index;let index=$index){<div class="pdf-slide"><h4>صحنه {{index+1}}</h4><label>عنوان صحنه <input [name]="'storyTitle'+index" [(ngModel)]="scene.title" (ngModelChange)="invalidateVideo()" maxlength="100"></label><details><summary>متن اصلی سناریو</summary><p class="source-text">{{scene.source}}</p></details><label>گویندگی و زیرنویس <textarea [name]="'storyNarration'+index" [(ngModel)]="scene.narration" (ngModelChange)="invalidateVideo()" maxlength="3000" rows="5"></textarea></label>@if(scene.narrationTruncated){<p class="note">متن گویندگی پیشنهادی طولانی بود؛ بخش کامل را در متن اصلی ببین و بازبینی کن.</p>}<label>تصویر صحنه <input type="file" accept="image/png,image/jpeg" (change)="selectStoryImage($event, index)"></label>@if(scene.imageUrl){<img [src]="scene.imageUrl" [alt]="'تصویر صحنه '+(index+1)"><button type="button" class="btn btn-quiet" (click)="removeStoryImage(index)">حذف تصویر</button>}<label>صدای این صحنه <input type="file" accept="audio/*" (change)="selectStoryAudio($event, index)"></label>@if(scene.audioUrl){<audio controls [src]="scene.audioUrl"></audio><button type="button" class="btn btn-quiet" (click)="removeStoryAudio(index)">حذف صدای صحنه</button>}<label>زمان نسبی صحنه با صدای بارگذاری‌شده (۳ تا ۱۲۰ ثانیه) <input type="number" [name]="'storySeconds'+index" [(ngModel)]="scene.seconds" (ngModelChange)="invalidateVideo()" min="3" max="120"></label><button type="button" class="btn btn-quiet" (click)="removeStoryScene(index)">حذف صحنه</button></div>}<button type="button" class="btn btn-quiet" [disabled]="storyScenes.length >= 20" (click)="addStoryScene()">افزودن صحنه</button>}
              @if(pdfMode === 'story' && storyScenes.length){<p class="note">اگر تصویری انتخاب نکنی، برای هر صحنه یک تصویرسازی متحرک ساده بر اساس موضوع متن ساخته می‌شود. این تصویرسازی هوش مصنوعی نیست؛ متن و تصویر را بازبینی کن. تغییرهای صحنه در پروژه ذخیره نمی‌شوند.</p>}
              @if(pdfPages.length){<p class="note">استخراج صحنه و دیالوگ تقریبی است؛ متن را با PDF تطبیق بده و بخش‌های غیرآموزشی را حذف کن. با صدای سیستم زمان هر صحنه بر اساس همان صدا است؛ با یک فایل صوتی زمان‌بندی تقریبی است.</p><button type="button" class="btn btn-quiet" (click)="clearPdf()">حذف PDF و استفاده از سناریو</button>}</div>
          <div class="video-export"><h3>پروژه‌های من</h3><p class="note">برای نگهداری چند درس، هر پروژه را ذخیره کن. باز کردن پروژه جایگزین پیش‌نویس فعلی می‌شود؛ ابتدا تغییراتت را ذخیره کن.</p><select name="project" [(ngModel)]="projectId"><option value="">پروژه جدید</option>@for(project of projects;track project.id){<option [value]="project.id">{{project.title || 'بدون عنوان'}}</option>}</select> <button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="saveProject()">ذخیره پروژه</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy || !projectId" (click)="openProject()">باز کردن</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy || !projectId" (click)="deleteProject()">حذف پروژه</button></div>
          <div><button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="saveDraft()">ذخیره پیش‌نویس</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="loadDraft()">باز کردن پیش‌نویس</button> <button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="deleteDraft()">حذف پیش‌نویس</button><p class="note">هر حساب یک پیش‌نویس دارد؛ ذخیره دوباره متن و فایل‌های انتخاب‌شده را جایگزین می‌کند. عکس و صدا هر کدام حداکثر ۱۰ مگابایت هستند؛ ویدئوی ساخته‌شده با تکلیف ارسال می‌شود. حذف پیش‌نویس پروژه‌های ذخیره‌شده را حذف نمی‌کند.</p>@if(draftMessage){<p role="status">{{draftMessage}}</p>}@if(draftError){<p class="error" role="alert">{{draftError}}</p>}</div>
          <label>عنوان درس <input name="title" [(ngModel)]="title" (ngModelChange)="invalidateVideo()" maxlength="100" required placeholder="مثلاً سفر به دنیای کسرها"></label>
          <label>سناریوی آموزشی <textarea name="scenario" [(ngModel)]="scenario" (ngModelChange)="invalidateVideo()" maxlength="3000" required rows="5" placeholder="معلم: دو به علاوه سه چند می‌شود؟&#10;دانش‌آموز: پنج می‌شود!"></textarea></label>
          <p class="note">برای گفت‌وگو، هر نوبت را در خط جداگانه با «معلم:» یا «دانش‌آموز:» بنویس. هنگام ساخت صدا، نوبت‌ها جدا خوانده می‌شوند؛ برای صدای معلم می‌توانی Charon را در بخش صدای شخصیت‌ها انتخاب کنی. صدای کودک محلی و شبیه‌سازی‌شده است. اگر صدای کامل صحنه را بارگذاری کنی، همان فایل پخش می‌شود.</p>
          <label>یا فایل متنی UTF-8 <input type="file" accept="text/plain,.txt" (change)="importText($event)"></label>@if(textImportError){<p class="error" role="alert">{{textImportError}}</p>}
          <button type="button" class="btn btn-quiet" (click)="storyFromText()">تبدیل سناریوی متنی به صحنه</button>@if(storyTextMessage){<p role="status">{{storyTextMessage}}</p>}
          @if(pdfMode === 'story' && storyScenes.length){<div class="video-export"><h3>صدای شخصیت‌ها</h3><p class="note">صدای کودک تغییر یافتهٔ صدای زن است. گزینه Charon آنلاین است، متن صحنه را به گوگل می‌فرستد و به حساب و کلید GEMINI_API_KEY روی سرور نیاز دارد؛ ممکن است مشمول هزینه باشد. صدای فایل انتخاب‌شده اولویت دارد.</p>@for(scene of storyScenes;track $index;let index=$index){<label>گوینده صحنه {{index+1}} <select [name]="'storyVoice'+index" [(ngModel)]="scene.voice" (ngModelChange)="invalidateVideo()"><option value="fa_female">زن محلی</option><option value="fa_male">مرد محلی</option><option value="fa_child">کودک (شبیه‌سازی‌شده)</option><option value="fa_charon">Charon آنلاین گوگل</option></select></label>}</div>}
          @if(pdfMode === 'story' && storyScenes.length){<div class="video-export"><h3>تصویرسازی با پایتون</h3><p class="note">برای هر صحنه تصویر جدید روی سرور ساخته می‌شود. مدل سبک است و تصویر دقیق یا متن فارسی را تضمین نمی‌کند؛ توضیح انگلیسی نتیجه بهتری می‌دهد. روی CPU ممکن است ساخت چند دقیقه طول بکشد.</p>@for(scene of storyScenes;track $index;let index=$index){<label>توضیح تصویر صحنه {{index+1}} <input [name]="'imagePrompt'+index" [(ngModel)]="scene.imagePrompt" maxlength="1000" placeholder="اختیاری؛ مثلاً children learning math in a classroom"></label><button type="button" class="btn btn-quiet" [disabled]="imageBusy !== -1 || videoGenerating" (click)="generateStoryImage(index)">{{imageBusy === index ? 'در حال ساخت تصویر…' : 'ساخت تصویر صحنه '+(index+1)}}</button> <button type="button" class="btn btn-quiet" (click)="downloadStoryImage(index)">دریافت تصویر ساده {{index+1}}</button>}@if(illustrationError){<p class="error" role="alert">{{illustrationError}}</p>}</div>}
          <div class="video-export"><h3>صحنه‌های دلخواه ویدئو</h3><p class="note">اختیاری: برای هر صحنه متن و زمان جداگانه تعیین کن. با فعال بودن صحنه‌ها، متن آنها در ویدئو استفاده می‌شود.</p>@for(scene of scenes;track $index;let index=$index){<label>متن صحنه {{index+1}} <textarea [name]="'sceneText'+index" [(ngModel)]="scene.text" (ngModelChange)="invalidateVideo()" maxlength="1000" rows="3"></textarea></label><label>زمان صحنه (۳ تا ۲۰ ثانیه) <input type="number" [name]="'sceneTime'+index" [(ngModel)]="scene.seconds" (ngModelChange)="invalidateVideo()" min="3" max="20"></label><button type="button" class="btn btn-quiet" (click)="removeScene(index)">حذف صحنه</button>}<button type="button" class="btn btn-quiet" [disabled]="scenes.length >= 20" (click)="addScene()">افزودن صحنه</button></div>
          <div class="uploads">
            <label>عکس معلم کوچک <input type="file" accept="image/png,image/jpeg" (change)="selectFile($event, 'image')"><small>اختیاری؛ PNG یا JPEG که اجازه استفاده از آن را داری.</small></label>
            @if(imageUrl){<button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="removeDraftMedia('image')">حذف عکس از پیش‌نویس</button>}
            <label>صدای درس <input type="file" accept="audio/*" (change)="selectFile($event, 'audio')"><small>برای صدای طبیعی‌تر، صدای واقعی خودت یا گوینده را بارگذاری یا در پایین ضبط کن؛ صدای انتخاب‌شده در ویدئو استفاده می‌شود.</small></label>
            @if(audioUrl){<audio controls [src]="audioUrl">مرورگر شما پخش صدا را پشتیبانی نمی‌کند.</audio>}
            <div><button type="button" class="btn btn-quiet" [disabled]="recording || recordingBusy" (click)="startRecording()">ضبط صدا با میکروفون</button> @if(recording){<button type="button" class="btn btn-quiet" (click)="stopRecording()">پایان ضبط</button>} <button type="button" class="btn btn-quiet" (click)="speakScenario()">خواندن سناریو با صدای دستگاه</button><p class="note">دکمه خواندن فقط پیش‌نمایش است. اگر برای ویدئو صدا انتخاب نکنی، موتور صدای فارسی نصب‌شده روی سرور گویندگی می‌سازد.</p>@if(recordingError){<p class="error" role="alert">{{recordingError}}</p>}</div>
            @if(audioUrl){<button type="button" class="btn btn-quiet" [disabled]="draftBusy" (click)="removeDraftMedia('audio')">حذف صدا از پیش‌نویس</button>}
          </div>
          <div class="video-export"><h2>ساخت ویدئوی آموزشی</h2><p>متن، PDF یا فایل صدا را انتخاب کن. اگر فقط صدا بدهی، متن آن به‌صورت محلی و تقریبی استخراج می‌شود. ساخت به اندازه زمان ویدئو طول می‌کشد؛ صفحه را باز نگه دار.</p>
            <label>حداقل زمان هر صحنه (۳ تا ۲۰ ثانیه)<input type="number" name="sceneSeconds" min="3" max="20" step="1" [(ngModel)]="sceneSeconds" (ngModelChange)="invalidateVideo()"></label>
            <button type="button" class="btn btn-primary" [disabled]="videoGenerating || imageBusy !== -1" (click)="generateVideo()">{{videoGenerating ? 'در حال ساخت ویدئو…' : 'ساخت ویدئوی WebM'}}</button>
            @if(videoGenerating){<p role="status">{{videoStage}}</p><button type="button" class="btn" (click)="cancelVideo()">لغو ساخت</button>}
            @if(videoError){<p class="error" role="alert">{{videoError}}</p>}
            @if(transcriptionNotice){<p role="status">{{transcriptionNotice}}</p>}
            @if(videoUrl){<p role="status">ویدئو آماده است.</p><video controls [src]="videoUrl"></video><a class="btn" [href]="videoUrl" download="lesson.webm">دریافت ویدئو</a>}
            @if(auth.hasRole('TEACHER')){<div><h3>انتشار برای کلاس</h3><label>کلاس <select name="teacherClass" [ngModel]="teacherClassId" (ngModelChange)="selectTeacherClass($event)"><option value="">انتخاب کلاس</option>@for(room of teacherClasses;track room.id){<option [value]="room.id">{{room.title}}</option>}</select></label><label>درس <select name="teacherCourse" [(ngModel)]="teacherCourseId"><option value="">انتخاب درس</option>@for(course of teacherCourses;track course.courseId){<option [value]="course.courseId">{{course.title}}</option>}</select></label><p class="note">ویدئو فقط برای دانش‌آموزان همین کلاس که به درس دسترسی دارند منتشر می‌شود.</p><label><input type="checkbox" name="teacherPermission" [(ngModel)]="teacherPermission"> تأیید می‌کنم اجازه لازم برای انتشار تصویر، صدا و محتوا را بررسی کرده‌ام.</label><button type="button" class="btn btn-primary" [disabled]="!teacherPermission || !videoBlob || !teacherClassId || !teacherCourseId || publishBusy" (click)="publishTeacherVideo()">انتشار ویدئو</button>@if(publishMessage){<p role="status">{{publishMessage}}</p>}@if(publishError){<p class="error" role="alert">{{publishError}}</p>}@for(video of teacherVideos;track video.id){<p>{{video.title}} <button type="button" class="btn btn-quiet" [disabled]="publishBusy" (click)="deleteTeacherVideo(video.id)">توقف انتشار</button></p>}</div>}
            <p class="note">صدا حداکثر پنج دقیقه است. خروجی از تصاویر انتخاب‌شده یا تصویرسازی متحرک ساده استفاده می‌کند.</p>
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
    .pdf-slide{margin:1rem 0;padding:1rem;border:1px solid #d9e3f1;border-radius:.8rem;background:#f6f9ff}.pdf-slide h4{margin:0 0 .75rem}.pdf-slide img{display:block;max-width:100%;max-height:220px;margin:auto;border-radius:.4rem;box-shadow:0 2px 8px #12284420}.source-text{white-space:pre-wrap;line-height:1.9;max-height:20rem;overflow:auto}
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
  videoGenerating = false; videoError = ''; videoStage = ''; transcriptionNotice = ''; videoUrl = ''; videoBlob?: Blob; sceneSeconds = 5; private videoAbort?: AbortController;
  pdfPages: {image:string; caption:string; seconds:number}[] = []; pdfBusy = false; pdfMessage = ''; pdfError = '';
  storyScenes: StoryboardScene[] = []; pdfMode: 'pages' | 'story' = 'pages'; storyTextMessage = ''; illustrationError = ''; imageBusy = -1; textImportError = '';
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
  async importPdf(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0]; input.value = '';
    if (!file || this.pdfBusy) return;
    if (file.size === 0 || file.size > 10 * 1024 * 1024 || !file.name.toLowerCase().endsWith('.pdf')) { this.pdfError = 'یک فایل PDF با حجم حداکثر ۱۰ مگابایت انتخاب کنید.'; return; }
    this.pdfBusy = true; this.pdfError = ''; this.pdfMessage = '';
    try {
      const data = new FormData(); data.append('file', file);
      const result = await firstValueFrom(this.http.post<{pages:{image:string;text:string}[]}>('/api/v1/me/lesson-studio/pdf', data));
      if (!result.pages?.length) throw new Error('empty');
      this.invalidateVideo(); this.releaseStoryImages(); this.pdfPages = result.pages.map(page => ({image:page.image, caption:page.text.replace(/\s+/g, ' ').slice(0, 160), seconds:15}));
      if (!this.title.trim()) this.title = file.name.replace(/\.pdf$/i, '').slice(0, 100);
      const extracted = result.pages.map(page => page.text).filter(Boolean).join('\n\n');
      const detectedScenes = extractStoryboard(extracted);
      this.storyScenes = detectedScenes.slice(0, 20).map(scene => ({...scene, voice:suggestedVoice(scene.narration)})); this.pdfMode = this.storyScenes.length ? 'story' : 'pages';
      if (!this.scenario.trim() && extracted.trim()) this.scenario = extracted.slice(0, 3000);
      this.pdfMessage = `${result.pages.length} صفحه و ${detectedScenes.length} صحنه شناسایی شد. ${detectedScenes.length > 20 ? 'فقط ۲۰ صحنه اول وارد شده‌اند؛ برای بقیه، فایل را جداگانه آماده کنید. ' : ''}متن استخراج‌شده و گویندگی پیشنهادی را بررسی کنید.`;
    } catch (error) { this.pdfError = error instanceof HttpErrorResponse && error.status === 400 ? 'فایل باید سالم، بدون رمز و حداکثر ۱۰ صفحه باشد.' : 'آماده‌سازی PDF ناموفق بود؛ اتصال و دسترسی معلم را بررسی کنید.'; }
    finally { this.pdfBusy = false; }
  }
  clearPdf(): void { this.invalidateVideo(); this.releaseStoryImages(); this.storyScenes = []; this.pdfPages = []; this.pdfMode = 'pages'; this.pdfMessage = ''; this.pdfError = ''; }
  async importText(event:Event):Promise<void> {
    const input = event.target as HTMLInputElement; const file = input.files?.[0]; input.value = ''; this.textImportError = '';
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.txt') || file.size > 100 * 1024) { this.textImportError = 'فایل متنی با حجم حداکثر ۱۰۰ کیلوبایت انتخاب کنید.'; return; }
    try {
      const content = (await file.text()).trim();
      if (!content || content.length > 3000 || content.includes('\ufffd')) { this.textImportError = 'فایل باید UTF-8، غیرخالی و حداکثر ۳۰۰۰ نویسه باشد.'; return; }
      this.clearPdf(); this.scenario = content; this.scenes = [];
      if (!this.title.trim()) this.title = file.name.replace(/\.txt$/i, '').slice(0, 100);
    } catch { this.textImportError = 'خواندن فایل متنی ناموفق بود.'; }
  }
  private releaseStoryImages(): void { this.storyScenes.forEach(scene => { if (scene.imageUrl) URL.revokeObjectURL(scene.imageUrl); if (scene.audioUrl) URL.revokeObjectURL(scene.audioUrl); }); }
  async generateStoryImage(index:number):Promise<void> {
    if (this.imageBusy !== -1) return;
    const scene = this.storyScenes[index];
    const prompt = (scene.imagePrompt?.trim() || scene.source || scene.narration).trim().slice(0, 1000);
    if (!prompt) { this.illustrationError = 'توضیح تصویر یا متن صحنه را وارد کنید.'; return; }
    const previousImage = scene.imageUrl;
    this.imageBusy = index; this.illustrationError = '';
    try {
      const image = await firstValueFrom(this.http.post('/api/v1/me/lesson-studio/generate-image', {prompt}, {responseType:'blob'}));
      if (this.storyScenes[index] !== scene || scene.imageUrl !== previousImage || (scene.imagePrompt?.trim() || scene.source || scene.narration).trim().slice(0, 1000) !== prompt) { this.illustrationError = 'صحنه تغییر کرد؛ تصویر ساخته‌شده اعمال نشد.'; return; }
      this.invalidateVideo();
      if (scene.imageUrl) URL.revokeObjectURL(scene.imageUrl);
      scene.imageUrl = URL.createObjectURL(image);
    } catch { this.illustrationError = 'ساخت تصویر ناموفق بود؛ آماده بودن مدل و حافظه دستگاه را بررسی کنید.'; }
    finally { this.imageBusy = -1; }
  }
  async downloadStoryImage(index:number):Promise<void> {
    this.illustrationError = '';
    const scene = this.storyScenes[index];
    try {
      const image = await createLessonImage(`${scene.title}\n${scene.source}\n${scene.narration}`);
      const url = URL.createObjectURL(image);
      const link = document.createElement('a'); link.href = url; link.download = `lesson-scene-${index + 1}.png`; link.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch { this.illustrationError = 'ساخت تصویر صحنه ناموفق بود.'; }
  }
  async storyFromText(): Promise<void> {
    const text = this.scenario.trim();
    if (!text) { this.storyTextMessage = 'ابتدا متن سناریو را وارد کنید.'; return; }
    const detected = extractStoryboard(text);
    if (detected.length > 20) { this.storyTextMessage = 'سناریو بیش از ۲۰ صحنه دارد؛ آن را به چند بخش تقسیم کنید.'; return; }
    let planned: StoryboardScene[] = detected;
    if (!planned.length) {
      try {
        this.storyTextMessage = 'در حال تقسیم متن به صحنه…';
        const result = await firstValueFrom(this.http.post<{scenes:{text:string;seconds:number}[]}>('/api/v1/me/lesson-studio/plan-scenes', {text}));
        if (this.scenario.trim() !== text) { this.storyTextMessage = 'متن تغییر کرد؛ دوباره صحنه‌بندی را اجرا کنید.'; return; }
        planned = result.scenes.map((scene, index) => ({title:`صحنه ${index + 1}`,source:scene.text,narration:scene.text,seconds:scene.seconds,imageUrl:'',narrationTruncated:false,narrationFallback:true}));
      } catch { this.storyTextMessage = 'صحنه‌بندی محلی در دسترس نیست؛ دوباره تلاش کنید.'; return; }
    }
    this.invalidateVideo(); this.releaseStoryImages(); this.pdfPages = [];
    this.storyScenes = planned.map(scene => ({...scene, voice:suggestedVoice(scene.narration)}));
    this.pdfMode = 'story';
    this.storyTextMessage = `${this.storyScenes.length} صحنه آماده ویرایش است؛ برای هر صحنه می‌توانید تصویر و صدای جداگانه انتخاب کنید.`;
  }
  selectStoryAudio(event:Event, index:number):void {
    const input = event.target as HTMLInputElement; const file = input.files?.[0]; input.value = '';
    if (!file) return;
    if (!file.type.startsWith('audio/') || file.size === 0 || file.size > 10 * 1024 * 1024) { this.videoError = 'فایل صوتی معتبر با حجم حداکثر ۱۰ مگابایت انتخاب کنید.'; return; }
    this.removeStoryAudio(index); this.storyScenes[index].audioUrl = URL.createObjectURL(file); this.videoError = '';
  }
  removeStoryAudio(index:number):void { this.invalidateVideo(); const scene = this.storyScenes[index]; if (scene.audioUrl) URL.revokeObjectURL(scene.audioUrl); scene.audioUrl = ''; }
  selectStoryImage(event:Event, index:number):void {
    const input=event.target as HTMLInputElement; const file=input.files?.[0]; input.value='';
    if (!file) return;
    if (!['image/jpeg','image/png'].includes(file.type) || file.size === 0 || file.size > 10 * 1024 * 1024) { this.pdfError='تصویر هر صحنه باید PNG یا JPEG و حداکثر ۱۰ مگابایت باشد.'; return; }
    this.invalidateVideo(); this.pdfError=''; this.removeStoryImage(index); this.storyScenes[index].imageUrl=URL.createObjectURL(file);
  }
  removeStoryImage(index:number):void { this.invalidateVideo(); const scene=this.storyScenes[index]; if(scene.imageUrl)URL.revokeObjectURL(scene.imageUrl); scene.imageUrl=''; }
  removeStoryScene(index:number):void { this.removeStoryImage(index); this.removeStoryAudio(index); this.storyScenes.splice(index,1); if(!this.storyScenes.length)this.pdfMode='pages'; }
  addStoryScene():void { this.invalidateVideo(); this.storyScenes.push({title:'صحنه جدید',source:'',narration:'',seconds:15,imageUrl:'',voice:'fa_female',narrationTruncated:false,narrationFallback:false}); }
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
      recorder.start();this.recording=true;this.recordingTimer=window.setTimeout(()=>this.stopRecording(),300000);
    } catch(error) { this.recordingError=error instanceof Error ? error.message : 'دسترسی به میکروفون ممکن نشد.'; }
    finally { this.recordingBusy=false; }
  }
  stopRecording():void { if(this.voiceRecorder?.state==='recording')this.voiceRecorder.stop();else{this.microphone?.getTracks().forEach(track=>track.stop());this.microphone=undefined;this.recording=false;} }
  speakScenario():void { if(!('speechSynthesis' in window)){this.recordingError='خواندن متن در این مرورگر پشتیبانی نمی‌شود.';return;}if(!this.scenario.trim()){this.recordingError='ابتدا سناریو را وارد کن.';return;}speechSynthesis.cancel();const utterance=new SpeechSynthesisUtterance(this.scenario);utterance.lang='fa-IR';speechSynthesis.speak(utterance); }
  invalidatePreview():void { this.lesson=null;this.answered=false; }

  async loadTeacherClasses():Promise<void> { try { this.teacherClasses = await firstValueFrom(this.http.get<{id:string;title:string}[]>('/api/v1/teacher/classes')); } catch { this.publishError = 'دریافت کلاس‌ها ناموفق بود.'; } }
  async selectTeacherClass(id:string):Promise<void> { this.teacherClassId=id; this.teacherCourseId=''; this.teacherCourses=[]; this.teacherVideos=[]; this.publishError=''; if(!id)return; try { const [courses,videos] = await Promise.all([firstValueFrom(this.http.get<{courseId:string;title:string}[]>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/courses')), firstValueFrom(this.http.get<{id:string;title:string}[]>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/studio-videos'))]); if(this.teacherClassId===id){this.teacherCourses=courses;this.teacherVideos=videos;} } catch { if(this.teacherClassId===id)this.publishError='دریافت درس‌ها یا ویدئوها ناموفق بود.'; } }
  async publishTeacherVideo():Promise<void> { if(!this.videoBlob || !this.teacherClassId || !this.teacherCourseId || !this.teacherPermission || this.publishBusy)return; if(this.videoBlob.size>10*1024*1024){this.publishError='حجم ویدئو باید حداکثر ۱۰ مگابایت باشد.';return;} this.publishBusy=true;this.publishError='';this.publishMessage=''; const room=this.teacherClassId; try { const data=new FormData();data.append('courseId',this.teacherCourseId);data.append('title',this.title.trim() || (this.scenario.trim() ? 'درس آموزشی' : 'آموزش صوتی'));data.append('scenario',this.scenario.trim() || 'محتوای صوتی آموزشی؛ متن صدا استخراج نشده است.');data.append('permissionConfirmed','true');data.append('file',this.videoBlob,'lesson.webm');await firstValueFrom(this.http.post('/api/v1/teacher/classes/'+encodeURIComponent(room)+'/studio-videos',data));this.teacherPermission=false;this.publishMessage='ویدئو برای کلاس منتشر شد.';await this.selectTeacherClass(room); } catch {this.publishError='انتشار ویدئو ناموفق بود.';} finally {this.publishBusy=false;} }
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
    const file = (event.target as HTMLInputElement).files?.[0];
    (event.target as HTMLInputElement).value = '';
    if (!file) return;
    if (kind === 'audio' && (file.size === 0 || file.size > 10 * 1024 * 1024 || !file.type.startsWith('audio/'))) { this.videoError = 'فایل صوتی معتبر با حجم حداکثر ۱۰ مگابایت انتخاب کنید.'; return; }
    this.invalidateVideo(); this.videoError = '';
    const previous = kind === 'image' ? this.imageUrl : this.audioUrl;
    if (previous) URL.revokeObjectURL(previous);
    const url = URL.createObjectURL(file);
    if (kind === 'image') { this.imageUrl = url; this.imageFile = file; } else { this.audioUrl = url; this.audioFile = file; }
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
      this.clearPdf();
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
  async deleteDraft():Promise<void>{if(!confirm('پیش‌نویس و فایل‌های آن حذف شود؟ پروژه‌های ذخیره‌شده باقی می‌مانند.'))return;this.draftBusy=true;this.draftError='';try{await firstValueFrom(this.http.delete('/api/v1/me/lesson-studio/draft'));this.title='';this.scenario='';this.question='';this.correct='';this.wrong='';this.scenes=[];this.extraQuestions=[];this.sceneSeconds=5;this.clearPdf();if(this.imageUrl)URL.revokeObjectURL(this.imageUrl);if(this.audioUrl)URL.revokeObjectURL(this.audioUrl);this.imageUrl='';this.audioUrl='';this.imageFile=undefined;this.audioFile=undefined;this.draftMessage='پیش‌نویس حذف شد.';}catch{this.draftError='حذف پیش‌نویس ناموفق بود.';}finally{this.draftBusy=false;}}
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
    if (!this.scenario.trim() && !this.pdfPages.length && !this.storyScenes.length && !this.scenes.length && this.audioFile) {
      this.videoError = ''; this.transcriptionNotice = ''; this.videoGenerating = true;
      const controller = new AbortController(); this.videoAbort = controller;
      let transcript = '';
      try {
        this.videoStage = 'در حال تبدیل صدای فارسی به متن؛ این مرحله ممکن است چند دقیقه طول بکشد…';
        const data = new FormData(); data.append('file', this.audioFile, this.audioFile.name);
        const response = await firstValueFrom(this.http.post<{text:string}>('/api/v1/me/lesson-studio/transcribe', data).pipe(takeUntil(fromEvent(controller.signal, 'abort'))));
        if (!controller.signal.aborted) transcript = response.text;
      } catch (error) {
        if (!controller.signal.aborted) this.videoError = error instanceof HttpErrorResponse && error.error?.message ? error.error.message : 'تبدیل صدا به متن ناموفق بود؛ متن درس را دستی وارد کنید یا دوباره تلاش کنید.';
      } finally {
        this.videoStage = ''; this.videoGenerating = false;
        if (this.videoAbort === controller) this.videoAbort = undefined;
      }
      if (transcript && !controller.signal.aborted) {
        this.scenario = transcript;
        this.transcriptionNotice = 'متن استخراج‌شده تقریبی است؛ آن را بررسی و در صورت نیاز اصلاح کنید و ویدئو را دوباره بسازید.';
        await this.generateVideo();
      }
      return;
    }
    const scenario = this.scenario.trim();
    const title = this.title.trim() || (scenario ? 'درس آموزشی' : 'آموزش صوتی');
    if (!scenario && !this.pdfPages.length && !this.storyScenes.length && !this.audioUrl && !this.scenes.length) { this.videoError = 'متن، فایل PDF یا صدای آموزشی وارد کنید.'; return; }
    if (this.pdfPages.length && this.pdfMode === 'pages' && !scenario && !this.audioUrl) { this.videoError = 'متن PDF استخراج نشد؛ متن درس را وارد یا صدای آن را انتخاب کنید.'; return; }
    if (!Number.isInteger(this.sceneSeconds) || this.sceneSeconds < 3 || this.sceneSeconds > 20) { this.videoError = 'زمان هر صحنه باید عددی بین ۳ و ۲۰ ثانیه باشد.'; return; }
    let videoScenes: StoryboardScene[] = this.pdfMode === 'story' ? this.storyScenes : [];
    if (!this.pdfPages.length && !videoScenes.length) {
      const extracted = extractStoryboard(scenario);
      if (extracted.length > 20) { this.videoError = 'سناریو بیش از ۲۰ صحنه دارد؛ آن را به چند بخش تقسیم کنید.'; return; }
      videoScenes = this.scenes.length ? this.scenes.map((scene, index) => ({title:`صحنه ${index + 1}`, source:scene.text, narration:scene.text, seconds:scene.seconds, imageUrl:'', narrationTruncated:false, narrationFallback:true, voice:suggestedVoice(scene.text)})) : extracted.length ? extracted.map(scene => ({...scene, voice:suggestedVoice(scene.narration)})) : [{title:'درس آموزشی', source:scenario, narration:scenario, seconds:scenario ? 15 : 3, imageUrl:this.imageUrl, narrationTruncated:false, narrationFallback:true, voice:'fa_female'}];
    }
    const useStory = videoScenes.length > 0;
    if (useStory && videoScenes.some(scene => !scene.title.trim() || (!scene.narration.trim() && !this.audioUrl && !scene.audioUrl) || !Number.isInteger(scene.seconds) || scene.seconds < 3 || scene.seconds > 120)) { this.videoError = 'عنوان، متن یا صدای هر صحنه و زمان ۳ تا ۱۲۰ ثانیه‌ای آن را کامل کنید.'; return; }
    if (!useStory && this.pdfPages.some(page => !Number.isInteger(page.seconds) || page.seconds < 3 || page.seconds > 120)) { this.videoError = 'زمان هر صفحه PDF باید عددی بین ۳ و ۱۲۰ ثانیه باشد.'; return; }
    if (!useStory && !this.pdfPages.length && this.scenes.some(scene => !scene.text.trim() || !Number.isInteger(scene.seconds) || scene.seconds < 3 || scene.seconds > 20)) { this.videoError = 'متن و زمان ۳ تا ۲۰ ثانیه‌ای هر صحنه را کامل کن.'; return; }
    if (useStory && videoScenes.some(scene => scene.audioUrl) && !videoScenes.every(scene => scene.audioUrl)) { this.videoError = 'برای استفاده از صدای جداگانه، صدای همه صحنه‌ها را انتخاب کنید.'; return; }
    this.videoError = ''; this.videoGenerating = true;
    if (this.videoUrl) { URL.revokeObjectURL(this.videoUrl); this.videoUrl = ''; } this.videoBlob = undefined;
    const controller = new AbortController(); this.videoAbort = controller;
    const generatedAudioUrls:string[] = [];
    try {
      if (scenario && !this.pdfPages.length && !this.storyScenes.length && !this.scenes.length && !extractStoryboard(scenario).length) {
        this.videoStage = 'در حال تقسیم متن درس به صحنه‌های آموزشی…';
        const plan = await firstValueFrom(this.http.post<{scenes:{text:string;seconds:number}[]}>('/api/v1/me/lesson-studio/plan-scenes', {text:scenario}).pipe(takeUntil(fromEvent(controller.signal, 'abort'))));
        if (controller.signal.aborted) return;
        if (!plan.scenes.length || plan.scenes.length > 20) throw new Error('صحنه‌بندی متن ناموفق بود.');
        videoScenes = plan.scenes.map((scene, index) => ({title:`صحنه ${index + 1}`,source:scene.text,narration:scene.text,seconds:scene.seconds,imageUrl:this.imageUrl,narrationTruncated:false,narrationFallback:true,voice:suggestedVoice(scene.text)}));
      }
      if (useStory && !this.audioUrl) videoScenes = videoScenes.flatMap(scene => scene.audioUrl ? [scene] : splitDialogueScene(scene));
      if (videoScenes.length > 24) throw new Error('تعداد نوبت‌های گفتگو بیش از ۲۴ است؛ سناریو را به چند ویدئو تقسیم کنید.');
      const sceneAudioUrls = useStory && videoScenes.every(scene => scene.audioUrl) ? videoScenes.map(scene => scene.audioUrl!) : [];
      if ((this.pdfPages.length || useStory) && !this.audioUrl && !sceneAudioUrls.length) {
        try {
          const texts = useStory ? videoScenes.map(scene => dialogueSpeech(scene.narration.trim())) : [scenario];
          for (let index=0; index<texts.length; index++) {
            if (useStory && videoScenes[index].audioUrl) { generatedAudioUrls.push(videoScenes[index].audioUrl!); continue; }
            this.videoStage = `در حال ساخت صدای صحنه ${index+1} از ${texts.length}…`;
            const speech = await firstValueFrom(this.http.post('/api/v1/me/lesson-studio/system-speech', {text:texts[index], ...(useStory ? {voice:videoScenes[index].voice || 'fa_female'} : {})}, {responseType:'blob'}).pipe(takeUntil(fromEvent(controller.signal, 'abort'))));
            if (controller.signal.aborted) return;
            generatedAudioUrls.push(URL.createObjectURL(speech));
          }
        } catch { throw new Error('ساخت صدا ناموفق بود. برای Charon کلید API و اتصال سرویس لازم است؛ یا فایل صدا بارگذاری و ضبط کنید.'); }
      }
      this.videoStage = 'در حال ضبط ویدئو؛ صفحه را باز نگه دارید.';
      const video = await createLessonVideo({ title, scenario, question: this.question.trim(), imageUrl: this.imageUrl, audioUrl: sceneAudioUrls.length ? '' : this.audioUrl || (!useStory ? generatedAudioUrls[0] || '' : ''), secondsPerScene: this.sceneSeconds, scenes: this.scenes, pdfPages: this.pdfPages, storyScenes:useStory ? videoScenes : undefined, sceneAudioUrls:useStory ? (sceneAudioUrls.length ? sceneAudioUrls : generatedAudioUrls.length ? generatedAudioUrls : undefined) : undefined }, controller.signal);
      if (!controller.signal.aborted) { this.videoBlob = video; this.videoUrl = URL.createObjectURL(video); }
    } catch (error) {
      if (!controller.signal.aborted) this.videoError = error instanceof Error ? error.message : 'ساخت ویدئو ناموفق بود.';
    } finally { generatedAudioUrls.filter(url => !videoScenes.some(scene => scene.audioUrl === url)).forEach(url => URL.revokeObjectURL(url)); this.videoStage = ''; this.videoGenerating = false; if (this.videoAbort === controller) this.videoAbort = undefined; }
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
  ngOnDestroy(): void { this.cancelVideo(); this.releaseStoryImages(); if(this.voiceRecorder){this.voiceRecorder.onstop=null;this.stopRecording();}this.microphone?.getTracks().forEach(track=>track.stop());if(this.recordingTimer!==undefined)clearTimeout(this.recordingTimer);if('speechSynthesis' in window)speechSynthesis.cancel(); if (this.imageUrl) URL.revokeObjectURL(this.imageUrl); if (this.audioUrl) URL.revokeObjectURL(this.audioUrl); if (this.videoUrl) URL.revokeObjectURL(this.videoUrl); }
}
