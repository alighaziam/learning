import { CommonModule } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { debounceTime, distinctUntilChanged, Subject, switchMap, catchError, EMPTY, of } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../core/auth.service';

type ResourceKey = 'courses' | 'learners' | 'lessons' | 'enrollments' | 'assessments' | 'billing' | 'analytics' | 'notifications';
interface Column { key: string; label: string; }
interface DialogField { key:string; label:string; value:string; type?:'text'|'number'|'textarea'|'select'; options?:string[]; }
interface ResourceConfig { title: string; subtitle: string; endpoint?: string; collection?: 'content'|'items'; columns: Column[]; searchable?: boolean; statuses?: string[]; unavailable?: string; }

const RESOURCES: Record<ResourceKey, ResourceConfig> = {
  courses: { title:'مدیریت دوره‌ها', subtitle:'دوره‌های آموزشی را جست‌وجو و وضعیت انتشار آن‌ها را مدیریت کنید.', endpoint:'/api/v1/admin/catalog/courses', collection:'content', searchable:true, statuses:['DRAFT','PUBLISHED','ARCHIVED'], columns:[{key:'title',label:'عنوان دوره'},{key:'slug',label:'شناسه'},{key:'status',label:'وضعیت'},{key:'createdAt',label:'تاریخ ایجاد'}] },
  learners: { title:'مدیریت هنرجویان', subtitle:'کاربران ثبت‌شده و وضعیت حساب آن‌ها.', endpoint:'/api/v1/admin/users', collection:'items', searchable:true, statuses:['ACTIVE','SUSPENDED'], columns:[{key:'displayName',label:'نام هنرجو'},{key:'email',label:'ایمیل'},{key:'status',label:'وضعیت'},{key:'createdAt',label:'تاریخ عضویت'}] },
  assessments: { title:'مدیریت آزمون‌ها', subtitle:'آزمون‌ها و وضعیت انتشار آن‌ها.', endpoint:'/api/v1/admin/assessments', collection:'content', searchable:true, statuses:['DRAFT','PUBLISHED','ARCHIVED'], columns:[{key:'title',label:'عنوان آزمون'},{key:'courseId',label:'شناسه دوره'},{key:'status',label:'وضعیت'},{key:'updatedAt',label:'آخرین بروزرسانی'}] },
  lessons: { title:'محتوای آموزشی', subtitle:'برای مشاهده درس‌ها، شناسه دوره را وارد کنید.', columns:[], unavailable:'فهرست درس‌ها به شناسه دوره نیاز دارد؛ API درس‌ها در مسیر هر دوره ارائه شده است.' },
  enrollments: { title:'ثبت‌نام‌های آموزشی', subtitle:'ثبت‌نام‌های همه هنرجویان.', endpoint:'/api/v1/admin/lists/enrollments', searchable:true, statuses:['ACTIVE','COMPLETED','CANCELLED'], columns:[{key:'learnerSubject',label:'شناسه هنرجو'},{key:'courseId',label:'شناسه دوره'},{key:'status',label:'وضعیت'},{key:'enrolledAt',label:'تاریخ ثبت‌نام'}] },
  billing: { title:'امور مالی و صورتحساب', subtitle:'مدیریت صورتحساب‌ها.', endpoint:'/api/v1/admin/lists/invoices', searchable:true, statuses:['DRAFT','ISSUED','PAID','VOID'], columns:[{key:'invoiceNumber',label:'شماره صورتحساب'},{key:'id',label:'شناسه صورتحساب'},{key:'learnerSubject',label:'شناسه هنرجو'},{key:'amount',label:'مبلغ'},{key:'currency',label:'واحد پول'},{key:'status',label:'وضعیت'},{key:'createdAt',label:'تاریخ ایجاد'}] },
  analytics: { title:'گزارش‌ها و تحلیل‌ها', subtitle:'آمار رویدادهای ثبت‌شده در بازه زمانی انتخابی.', endpoint:'/api/v1/admin/analytics/events', columns:[], unavailable:'برای گزارش رویدادها بازه زمانی انتخاب کنید.' },
  notifications: { title:'اعلان‌ها', subtitle:'وضعیت درخواست‌های ارسال اعلان.', endpoint:'/api/v1/admin/lists/notifications', searchable:true, statuses:['PENDING','SENDING','SENT','FAILED','READ'], columns:[{key:'recipientSubject',label:'گیرنده'},{key:'channel',label:'کانال'},{key:'templateKey',label:'قالب'},{key:'status',label:'وضعیت'},{key:'attempts',label:'تعداد تلاش'},{key:'createdAt',label:'تاریخ ایجاد'}] }
};

@Component({
  selector:'pz-resource-page',
  standalone:true,
  imports:[CommonModule],
  template: `
    <div class="page-heading">
      <div><div class="eyebrow">فضای مدیریت / {{ config().title }}</div><h1>{{ config().title }}</h1><p>{{ config().subtitle }}</p></div>
      <div class="heading-actions">@if (total() !== null) { <span class="record-count">{{ total() }} رکورد</span> } @if(key==='courses' && auth.canWriteCourses){<button class="btn btn-primary" (click)="createCourse()">＋ ایجاد دوره جدید</button>}</div>
    </div>

    @if (mediaLesson(); as lesson) {
      <div class="modal-backdrop" role="presentation" (click)="closeMedia()">
        <section class="form-dialog media-dialog" role="dialog" aria-modal="true" aria-label="رسانه‌های درس" (click)="$event.stopPropagation()">
          <div class="dialog-heading"><div><span class="eyebrow">پیوست‌های آموزشی</span><h2>رسانه‌های {{lesson['title']}}</h2></div><button type="button" class="icon-button" aria-label="بستن" (click)="closeMedia()">×</button></div>
          <p>تصویر JPG یا PNG، ویدیوی MP4 یا WebM و صدای WebM تا حجم ۱۰۰ مگابایت</p>
          <label class="dialog-field">انتخاب تصویر، ویدیو یا صدا<input type="file" accept="image/jpeg,image/png,video/mp4,video/webm,audio/webm" (change)="selectMedia($event)" /></label>
          <button class="btn btn-primary" [disabled]="!mediaFile() || mediaBusy()" (click)="uploadMedia()">{{mediaBusy() ? 'در حال بارگذاری…' : 'بارگذاری فایل'}}</button>
          @if(mediaError()){<p class="operation-feedback error-state" role="alert">{{mediaError()}}</p>}
          @if(mediaPreviewUrl()){<div class="media-preview">@if(mediaPreviewType().startsWith('image/')){<img [src]="mediaPreviewUrl()" alt="پیش‌نمایش تصویر درس" />}@else if(mediaPreviewType().startsWith('audio/')){<audio controls [src]="mediaPreviewUrl()"></audio>}@else{<video controls [src]="mediaPreviewUrl()"></video>}</div>}
          <div class="media-list">@for(item of mediaItems();track item.name){<div><span>{{item.contentType.startsWith('image/') ? '🖼️ تصویر' : item.contentType.startsWith('audio/') ? '🎧 صدا' : '🎬 ویدیو'}} · {{(item.size / 1048576).toFixed(1)}} مگابایت · {{formatValue(item.createdAt)}}</span><button class="btn btn-quiet" (click)="previewMedia(item)">نمایش</button></div>}@empty {<p>هنوز فایلی برای این درس بارگذاری نشده است.</p>}</div>
        </section>
      </div>
    }

    @if (learnerDetail()) {
      <div class="modal-backdrop" role="presentation" (click)="learnerDetail.set(null)">
        <section class="form-dialog" role="dialog" aria-modal="true" aria-label="جزئیات هنرجو" (click)="$event.stopPropagation()">
          <div class="dialog-heading"><div><span class="eyebrow">پرونده کاربر</span><h2>جزئیات هنرجو</h2></div><button type="button" class="icon-button" aria-label="بستن" (click)="learnerDetail.set(null)">×</button></div>
          <dl class="learner-details">
            <dt>نام</dt><dd>{{learnerDetail()?.['displayName'] || '—'}}</dd>
            <dt>ایمیل</dt><dd>{{learnerDetail()?.['email'] || '—'}}</dd>
            <dt>شناسه</dt><dd>{{learnerDetail()?.['id'] || '—'}}</dd>
            <dt>وضعیت</dt><dd>{{statusLabel(learnerDetail()?.['status'])}}</dd>
            <dt>تاریخ عضویت</dt><dd>{{formatValue(learnerDetail()?.['createdAt'])}}</dd>
            <dt>آخرین بروزرسانی</dt><dd>{{formatValue(learnerDetail()?.['updatedAt'])}}</dd>
          </dl>
          <section class="learner-learning" aria-label="پیشرفت آموزشی"><h3>دوره‌ها و پیشرفت آموزشی</h3>
            @if(learnerCoursesLoading()){<p>در حال دریافت اطلاعات آموزشی...</p>}
            @if(learnerCoursesError()){<p class="error-state" role="alert">{{learnerCoursesError()}}</p><button class="btn btn-quiet" (click)="loadLearnerCourses()">تلاش دوباره</button>}
            @if(!learnerCoursesLoading() && !learnerCoursesError()){
              @for(course of learnerCourses();track course.courseId){<div class="learner-course"><div><strong>{{course.title || course.courseId}}</strong><small>{{statusLabel(course.status)}} · {{course.completedLessons}} درس تکمیل‌شده</small></div><span aria-hidden="true">📘</span></div>}
              @empty {<p>هنوز دوره‌ای برای این دانش‌آموز ثبت نشده است.</p>}
              @if(learnerCoursePages()>1){<div class="table-pagination"><span>{{rangeLabel(learnerCoursePage(),5,learnerCourseTotal())}} دوره</span><div><button [disabled]="learnerCoursePage()===0" (click)="learnerCoursePage.set(learnerCoursePage()-1);loadLearnerCourses()">قبلی</button><button [disabled]="learnerCoursePage()+1>=learnerCoursePages()" (click)="learnerCoursePage.set(learnerCoursePage()+1);loadLearnerCourses()">بعدی</button></div></div>}
            }
          </section>
          <div class="dialog-actions"><button type="button" class="btn btn-primary" (click)="learnerDetail.set(null)">بستن</button></div>
        </section>
      </div>
    }
    @if (confirmOpen()) {
      <div class="modal-backdrop" role="presentation">
        <section class="form-dialog confirm-dialog" role="alertdialog" aria-modal="true" aria-label="تأیید عملیات">
          <div class="dialog-heading"><div><span class="eyebrow">تأیید عملیات</span><h2>آیا مطمئن هستید؟</h2></div></div>
          <p class="confirm-message">{{confirmMessage()}}</p>
          <div class="dialog-actions"><button type="button" class="btn btn-quiet" (click)="cancelConfirmation()">انصراف</button><button type="button" class="btn btn-danger" (click)="acceptConfirmation()">تأیید و ادامه</button></div>
        </section>
      </div>
    }
    @if (dialogOpen()) {
      <div class="modal-backdrop" role="presentation" (click)="!savingDialog() && closeDialog()">
        <section class="form-dialog" role="dialog" aria-modal="true" [attr.aria-label]="dialogTitle()" (click)="$event.stopPropagation()">
          <div class="dialog-heading"><div><span class="eyebrow">فرم مدیریت</span><h2>{{dialogTitle()}}</h2></div><button type="button" class="icon-button" aria-label="بستن" [disabled]="savingDialog()" (click)="closeDialog()">×</button></div>
          <form (submit)="$event.preventDefault();submitDialog()">
            @if(error()){<p class="operation-feedback error-state" role="alert">{{error()}}</p>}
            @for (field of dialogFields(); track field.key) {
              <label class="dialog-field">{{field.label}}
                @if(field.type==='textarea'){<textarea rows="4" [value]="field.value" (input)="setDialogValue(field.key,$any($event.target).value)"></textarea>}
                @else if(field.type==='select'){<select [value]="field.value" (change)="setDialogValue(field.key,$any($event.target).value)">@for(option of field.options??[];track option){<option [value]="option">{{option}}</option>}</select>}
                @else {<input [type]="field.type??'text'" [value]="field.value" (input)="setDialogValue(field.key,$any($event.target).value)" [required]="['title','slug','prompt','courseId','learnerSubject','description','amount','currency','points','order','options','passingScorePercent','maxAttempts'].includes(field.key)"/>}
              </label>
              @if(key==='lessons' && field.key==='body') {
                <div class="choices"><button type="button" class="btn btn-quiet" (click)="toggleDictation()">{{dictating() ? '⏹ پایان گفتار' : '🎙️ تبدیل گفتار به متن'}}</button><button type="button" class="btn btn-quiet" (click)="toggleRecording()">{{recording() ? '⏹ پایان ضبط صدا' : '🔴 ضبط صدای معلم'}}</button></div>
                <small>برای گفتار و ضبط، اجازه میکروفون لازم است. تبدیل گفتار به پشتیبانی و سرویس مرورگر وابسته است.</small>
                @if(voiceMessage()){<p role="status">{{voiceMessage()}}</p>}
                @if(recordingUrl()){<p>صدای ضبط‌شده تا پیش از بارگذاری فقط روی دستگاه است.</p><audio controls [src]="recordingUrl()"></audio><a [href]="recordingUrl()" download="lesson-audio.webm">دانلود صدا</a>@if(voiceLessonId()){<button type="button" class="btn btn-primary" [disabled]="voiceUploading()" (click)="uploadRecording()">{{voiceUploading() ? 'در حال بارگذاری…' : 'ذخیره صدا برای درس'}}</button>}@else{<p>برای ذخیره صدا، ابتدا درس را ذخیره و سپس ویرایش کنید.</p>}}
              }
            }
            <div class="dialog-actions"><button type="button" class="btn btn-quiet" [disabled]="savingDialog()" (click)="closeDialog()">انصراف</button><button type="submit" class="btn btn-primary" [disabled]="savingDialog()">{{savingDialog()?'در حال ذخیره…':'ذخیره'}}</button></div>
          </form>
        </section>
      </div>
    }
    @if (key === 'billing') {
      <section class="panel resource-panel billing-actions">
        <div class="resource-toolbar"><div><h2>عملیات صورتحساب</h2><p>ایجاد، صدور یا ابطال صورتحساب از طریق API مدیریتی</p></div><button class="btn btn-primary" (click)="createInvoice()">＋ ایجاد صورتحساب</button></div>
        <div class="billing-id-row"><label>شناسه صورتحساب <input [value]="invoiceId()" (input)="invoiceId.set($any($event.target).value)" placeholder="شناسه صورتحساب موجود"/></label><div class="toolbar-actions"><button class="btn btn-primary" (click)="issueInvoice()">صدور صورتحساب</button><button class="btn btn-danger" (click)="voidInvoice()">ابطال صورتحساب</button></div></div>
        <p class="operation-feedback" [class.error-state]="operationError()" [class.success-state]="!operationError()" [hidden]="!operationMessage()">{{operationMessage()}}</p>
      </section>
    }
    @if (key === 'lessons') {
      <div class="media-notice" role="note"><strong>تصویر و ویدیو</strong><span>برای بارگذاری و نمایش پیوست‌ها، دکمه رسانه در ردیف هر درس را انتخاب کنید.</span></div>
      <section class="panel lesson-filter">
        <label>انتخاب دوره <select [value]="courseId()" (change)="courseId.set($any($event.target).value);page.set(0);courseId() ? loadLessons() : lessonReady.set(false)"><option value="">یک دوره انتخاب کنید</option>@for(course of courseOptions();track course['id']){<option [value]="course['id']">{{course['title']}}</option>}</select></label>
        <label>یا شناسه دوره <input [value]="courseId()" (input)="courseId.set($any($event.target).value)" placeholder="شناسه دوره را وارد کنید" /></label>
        <button class="btn btn-primary" (click)="loadLessons()">نمایش درس‌ها</button>
        @if (lessonReady()) { <button class="btn btn-quiet" (click)="createLesson()">＋ ایجاد درس</button> }
      </section>
      @if (lessonReady()) {
        <section class="panel resource-panel">
          <div class="resource-toolbar">
            <label class="resource-search"><span>⌕</span><input [value]="query()" (input)="searchInput.next($any($event.target).value)" placeholder="جست‌وجوی عنوان درس..." /></label>
            <div class="toolbar-actions">
              <select [value]="status()" (change)="status.set($any($event.target).value);page.set(0);loadLessons()"><option value="">همه وضعیت‌ها</option><option value="DRAFT">پیش‌نویس</option><option value="PUBLISHED">منتشرشده</option><option value="ARCHIVED">بایگانی</option></select>
              <select aria-label="تعداد درس در صفحه" [value]="size()" (change)="setPageSize(+$any($event.target).value);page.set(0);loadLessons()">@for(option of pageSizes;track option){<option [value]="option">{{option}} در صفحه</option>}</select>
              @if(query() || status()){<button class="btn btn-quiet" (click)="resetFilters()">پاک کردن فیلترها</button>}
            </div>
          </div>
          @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت درس‌ها...</div> }
          @if (error()) { <div class="state-panel error-state"><strong>عملیات ناموفق بود</strong><p>{{error()}}</p><button class="btn btn-quiet" (click)="loadLessons()">تلاش دوباره</button></div> }
          @if (!loading() && !error()) {
            <div class="table-scroll"><table><thead><tr><th>ردیف</th><th>عنوان درس</th><th>شناسه</th><th>ترتیب</th><th>وضعیت</th><th>عملیات</th></tr></thead><tbody>
              @for (row of rows(); track row['id']; let index = $index) { <tr><td>{{page()*size()+index+1}}</td><td>{{row['title']}}</td><td>{{row['slug']}}</td><td>{{row['order']}}</td><td><span class="status-pill" [class.success]="row['status']==='PUBLISHED'" [class.warning]="row['status']==='DRAFT'">{{statusLabel(row['status'])}}</span></td><td><div class="row-actions"><button class="table-action" aria-label="رسانه‌های درس" title="تصویر و ویدیو" (click)="openMedia(row)">▧</button><button class="table-action" aria-label="ویرایش درس" title="ویرایش درس" (click)="editLesson(row)">✎</button>@if(row['status']==='DRAFT'){<button class="table-action positive" aria-label="انتشار درس" title="انتشار درس" (click)="changeLessonStatus(row,'PUBLISHED')">✓</button>}@if(row['status']==='PUBLISHED'){<button class="table-action" aria-label="تبدیل به پیش‌نویس" title="تبدیل به پیش‌نویس" (click)="changeLessonStatus(row,'DRAFT')">↶</button>}<button class="table-action danger" aria-label="بایگانی درس" title="بایگانی درس" (click)="archiveLesson(row)">▣</button></div></td></tr> }
              @empty { <tr><td colspan="6" class="empty-state">برای این دوره درسی ثبت نشده است.</td></tr> }
            </tbody></table></div>
            <div class="table-pagination"><span>{{rangeLabel(page(), size(), total())}} درس</span><div><button [disabled]="page()===0" (click)="goToPage(page()-1)">قبلی</button>@for(p of pageNumbers(page(),pages());track p){<button [class.current-page]="p===page()" [attr.aria-current]="p===page() ? 'page' : null" (click)="goToPage(p)">{{p+1}}</button>}<button [disabled]="page()+1>=pages()" (click)="goToPage(page()+1)">بعدی</button></div></div>
          }
        </section>
      }
    } @else if (key === 'assessments') {
      @if (!selectedAssessment()) {
        <section class="panel resource-panel">
          <div class="resource-toolbar">
            <label class="resource-search"><span>⌕</span><input [value]="query()" (input)="searchInput.next($any($event.target).value)" placeholder="جست‌وجوی آزمون..." /></label>
            <div class="toolbar-actions">
              <select [value]="status()" (change)="status.set($any($event.target).value);page.set(0);load()"><option value="">همه وضعیت‌ها</option><option value="DRAFT">پیش‌نویس</option><option value="PUBLISHED">منتشرشده</option><option value="ARCHIVED">بایگانی</option></select>
              <select aria-label="تعداد آزمون در صفحه" [value]="size()" (change)="setPageSize(+$any($event.target).value);page.set(0);load()">@for(option of pageSizes;track option){<option [value]="option">{{option}} در صفحه</option>}</select>
              @if(query() || status()){<button class="btn btn-quiet" (click)="resetFilters()">پاک کردن فیلترها</button>}
              <button class="btn btn-primary" (click)="createAssessment()">＋ ایجاد آزمون</button>
            </div>
          </div>
          @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت آزمون‌ها...</div> }
          @if (error()) { <div class="state-panel error-state"><strong>عملیات ناموفق بود</strong><p>{{error()}}</p><button class="btn btn-quiet" (click)="load()">تلاش دوباره</button></div> }
          @if (!loading() && !error()) {
            <div class="table-scroll"><table><thead><tr><th>ردیف</th><th>عنوان آزمون</th><th>شناسه دوره</th><th>نمره قبولی</th><th>مدت آزمون</th><th>وضعیت</th><th>عملیات</th></tr></thead><tbody>
              @for (row of rows(); track row['id']; let index = $index) { <tr><td>{{page()*size()+index+1}}</td><td>{{row['title']}}</td><td>{{row['courseId']}}</td><td>{{row['passingScorePercent']}}٪</td><td>{{row['durationMinutes'] ? row['durationMinutes']+' دقیقه' : 'نامحدود'}}</td><td><span class="status-pill" [class.success]="row['status']==='PUBLISHED'" [class.warning]="row['status']==='DRAFT'">{{statusLabel(row['status'])}}</span></td><td><div class="row-actions"><button class="table-action" aria-label="مدیریت سؤال‌ها" title="مدیریت سؤال‌ها" (click)="openQuestions(row)">☷</button><button class="table-action" aria-label="ویرایش آزمون" title="ویرایش آزمون" (click)="editAssessment(row)">✎</button>@if(row['status']==='DRAFT'){<button class="table-action positive" aria-label="انتشار آزمون" title="انتشار آزمون" (click)="publishAssessment(row)">✓</button>}<button class="table-action danger" aria-label="بایگانی آزمون" title="بایگانی آزمون" (click)="archiveAssessment(row)">▣</button></div></td></tr> }
              @empty { <tr><td colspan="7" class="empty-state">آزمونی ثبت نشده است.</td></tr> }
            </tbody></table></div>
            <div class="table-pagination"><span>{{rangeLabel(page(), size(), total())}} آزمون</span><div><button [disabled]="page()===0" (click)="goToPage(page()-1)">قبلی</button>@for(p of pageNumbers(page(),pages());track p){<button [class.current-page]="p===page()" [attr.aria-current]="p===page() ? 'page' : null" (click)="goToPage(p)">{{p+1}}</button>}<button [disabled]="page()+1>=pages()" (click)="goToPage(page()+1)">بعدی</button></div></div>
          }
        </section>
      } @else {
        <section class="panel resource-panel">
          <div class="resource-toolbar"><div><h2>{{selectedAssessment()?.['title']}}</h2><p>مدیریت سؤال‌های این آزمون</p></div><div class="toolbar-actions"><select aria-label="تعداد سؤال در صفحه" [value]="questionSize()" (change)="setQuestionSize(+$any($event.target).value);questionPage.set(0);loadQuestions()">@for(option of pageSizes;track option){<option [value]="option">{{option}} در صفحه</option>}</select><button class="btn btn-quiet" (click)="closeQuestions()">بازگشت به آزمون‌ها</button><button class="btn btn-primary" (click)="createQuestion()">＋ افزودن سؤال</button></div></div>
          @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت سؤال‌ها...</div> }
          @if (error()) { <div class="state-panel error-state"><p>{{error()}}</p><button class="btn btn-quiet" (click)="loadQuestions()">تلاش دوباره</button></div> }
          @if (!loading() && !error()) {
            <div class="table-scroll"><table><thead><tr><th>ردیف</th><th>متن سؤال</th><th>نوع</th><th>امتیاز</th><th>ترتیب</th><th>گزینه‌ها</th><th>عملیات</th></tr></thead><tbody>
              @for (question of questions(); track question['id']; let index = $index) { <tr><td>{{questionPage()*questionSize()+index+1}}</td><td>{{question['prompt']}}</td><td>{{question['type']}}</td><td>{{question['points']}}</td><td>{{question['order']}}</td><td>{{question['options']?.length ?? 0}}</td><td><div class="row-actions"><button class="table-action" aria-label="ویرایش سؤال" title="ویرایش سؤال" (click)="editQuestion(question)">✎</button><button class="table-action danger" aria-label="حذف سؤال" title="حذف سؤال" (click)="deleteQuestion(question)">×</button></div></td></tr> }
              @empty { <tr><td colspan="7" class="empty-state">برای این آزمون سؤالی ثبت نشده است.</td></tr> }
            </tbody></table></div>
            <div class="table-pagination"><span>{{rangeLabel(questionPage(), questionSize(), questionTotal())}} سؤال</span><div><button [disabled]="questionPage()===0" (click)="questionPage.set(questionPage()-1);loadQuestions()">قبلی</button>@for(p of pageNumbers(questionPage(),questionPages());track p){<button [class.current-page]="p===questionPage()" [attr.aria-current]="p===questionPage() ? 'page' : null" (click)="questionPage.set(p);loadQuestions()">{{p+1}}</button>}<button [disabled]="questionPage()+1>=questionPages()" (click)="questionPage.set(questionPage()+1);loadQuestions()">بعدی</button></div></div>
          }
        </section>
      }
    } @else if (key === 'analytics') {
      <section class="panel analytics-filter">
        <label>از تاریخ <input type="datetime-local" [value]="from()" (input)="from.set($any($event.target).value)" /></label>
        <label>تا تاریخ <input type="datetime-local" [value]="to()" (input)="to.set($any($event.target).value)" /></label>
        <button class="btn btn-primary" (click)="loadAnalytics()">دریافت گزارش</button>
      </section>
      @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت گزارش...</div> }
      @if (error()) { <div class="state-panel error-state" role="alert"><strong>دریافت گزارش ناموفق بود</strong><p>{{error()}}</p><button class="btn btn-quiet" (click)="loadAnalytics()">تلاش دوباره</button></div> }
      @if (analytics(); as report) {
        <section class="stats-grid analytics-stats">
          <article class="stat-card"><div class="stat-top">کل رویدادها</div><strong>{{ report.totalEvents ?? 0 }}</strong></article>
          @for (item of report.eventsByType ?? []; track item.eventType) {
            <article class="stat-card"><div class="stat-top">{{ item.eventType }}</div><strong>{{ item.count }}</strong></article>
          }
        </section>
        @if(!loading() && !error()){
          <section class="panel chart-panel"><div class="panel-heading"><div><h2>ترکیب رویدادها</h2><p>تعداد هر نوع رویداد در بازه انتخاب‌شده</p></div></div>
            @for(item of report.eventsByType ?? [];track item.eventType){<div class="chart-row"><div class="chart-label"><span>{{item.eventType}}</span><strong>{{item.count}}</strong></div><div class="chart-track" role="meter" [attr.aria-label]="item.eventType" [attr.aria-valuenow]="item.count" aria-valuemin="0" [attr.aria-valuemax]="report.totalEvents || 1"><span [style.width.%]="report.totalEvents ? item.count * 100 / report.totalEvents : 0"></span></div></div>}
            @empty {<p class="muted-note">در این بازه رویدادی ثبت نشده است.</p>}
          </section>
        }
      }
    } @else if (config().endpoint) {
      <section class="panel resource-panel">
        <div class="resource-toolbar">
          <label class="resource-search"><span>⌕</span><input [value]="query()" (input)="searchInput.next($any($event.target).value)" placeholder="جست‌وجو در فهرست..." /></label>
          <div class="toolbar-actions">
            @if (config().statuses?.length) {
              <select [value]="status()" (change)="status.set($any($event.target).value); page.set(0); load()">
                <option value="">همه وضعیت‌ها</option>
                @for (s of config().statuses; track s) { <option [value]="s">{{ statusLabel(s) }}</option> }
              </select>
            }
            <select aria-label="تعداد ردیف در صفحه" [value]="size()" (change)="setPageSize(+$any($event.target).value); page.set(0); load()">@for(option of pageSizes;track option){<option [value]="option">{{option}} در صفحه</option>}</select>
            @if(query() || status()){<button class="btn btn-quiet" (click)="resetFilters()">پاک کردن فیلترها</button>}
            <button class="btn btn-quiet" (click)="load()">↻ بروزرسانی</button>
          </div>
        </div>
        @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت اطلاعات از سرور...</div> }
        @if (error()) { <div class="state-panel error-state"><strong>دریافت اطلاعات ناموفق بود</strong><p>{{ error() }}</p><button class="btn btn-quiet" (click)="load()">تلاش دوباره</button></div> }
        @if (!loading() && !error()) {
          <div class="table-scroll"><table><thead><tr><th>ردیف</th>@for (column of config().columns; track column.key) { <th>{{ column.label }}</th> } @if(key==='courses'||key==='learners'||key==='notifications'){<th>عملیات</th>}</tr></thead>
            <tbody>@for (row of rows(); track row['id']; let index = $index) { <tr><td>{{page()*size()+index+1}}</td>@for (column of config().columns; track column.key) { <td>@if(column.key === 'status'){<span class="status-pill" [class.success]="row[column.key] === 'PUBLISHED' || row[column.key] === 'ACTIVE'" [class.warning]="row[column.key] === 'DRAFT' || row[column.key] === 'SUSPENDED'">{{ statusLabel(row[column.key]) }}</span>} @else { {{ formatValue(row[column.key]) }} }</td> } @if(key==='courses'){<td>@if(auth.canWriteCourses){<div class="row-actions"><button class="table-action" aria-label="ویرایش دوره" title="ویرایش دوره" (click)="editCourse(row)">✎</button>@if(row['status']==='DRAFT'){<button class="table-action positive" aria-label="انتشار دوره" title="انتشار دوره" (click)="changeCourseStatus(row,'PUBLISHED')">✓</button>}@if(row['status']==='PUBLISHED'){<button class="table-action" aria-label="تبدیل به پیش‌نویس" title="تبدیل به پیش‌نویس" (click)="changeCourseStatus(row,'DRAFT')">↶</button>}<button class="table-action danger" aria-label="بایگانی دوره" title="بایگانی دوره" (click)="archiveCourse(row)">▣</button></div>} @else {<span>فقط مشاهده</span>}</td>} @if(key==='learners'){<td><div class="row-actions"><button class="table-action" aria-label="جزئیات هنرجو" title="جزئیات هنرجو" (click)="viewUser(row)">☷</button><button class="table-action" [attr.aria-label]="row['status']==='ACTIVE'?'تعلیق':'فعال‌سازی'" [title]="row['status']==='ACTIVE'?'تعلیق':'فعال‌سازی'" (click)="toggleUser(row)">{{row['status']==='ACTIVE'?'⊘':'✓'}}</button></div></td>} @if(key==='notifications'){<td>@if(row['retryable']){<button class="table-action positive" aria-label="ارسال مجدد اعلان ناموفق" title="ارسال مجدد اعلان" (click)="retryNotification(row)">↻</button>}@else if(row['status']==='FAILED'){<span>در انتظار تلاش خودکار</span>}@else{<span>—</span>}</td>}</tr> }
            @empty { <tr><td class="empty-state" [attr.colspan]="config().columns.length + 1 + ((key==='courses'||key==='learners'||key==='notifications') ? 1 : 0)">داده‌ای برای نمایش وجود ندارد.</td></tr> }</tbody>
          </table></div>
          <div class="table-pagination"><span>{{rangeLabel(page(), size(), total())}} رکورد</span><div><button [disabled]="page()===0" (click)="goToPage(page()-1)">قبلی</button>@for(p of pageNumbers(page(),pages());track p){<button [class.current-page]="p===page()" [attr.aria-current]="p===page() ? 'page' : null" (click)="goToPage(p)">{{p+1}}</button>}<button [disabled]="page()+1>=pages()" (click)="goToPage(page()+1)">بعدی</button></div></div>
        }
      </section>
      <div class="demo-note"><span>ⓘ</span> اطلاعات این فهرست مستقیماً از API بک‌اند دریافت می‌شود؛ هیچ داده نمایشی جایگزین پاسخ سرور نشده است.</div>
    } @else {
      <section class="panel unavailable-panel"><span class="unavailable-icon">ⓘ</span><h2>این بخش هنوز به API مدیریتی متصل نیست</h2><p>{{ config().unavailable }}</p><p class="muted">ساخت رابط کاربری بدون API واقعی باعث نمایش اطلاعات ساختگی می‌شود؛ به همین دلیل این بخش صادقانه غیرفعال نگه داشته شده است.</p></section>
    }
  `
})
export class ResourcePageComponent {
  private readonly route=inject(ActivatedRoute);
  private readonly http=inject(HttpClient);
  readonly auth=inject(AuthService);
  private readonly destroyRef=inject(DestroyRef);
  readonly key=this.route.snapshot.data['key'] as ResourceKey;
  readonly config=computed(()=>RESOURCES[this.key] ?? RESOURCES.courses);
  readonly pageSizes=[5,10,15,20,100];
  readonly query=signal(''); readonly status=signal(''); readonly page=signal(0); readonly size=signal(this.readPageSize(this.key)); readonly questionSize=signal(this.readPageSize('questions'));
  readonly mediaLesson=signal<Record<string,any>|null>(null); readonly mediaItems=signal<any[]>([]); readonly mediaFile=signal<File|null>(null); readonly mediaBusy=signal(false); readonly mediaError=signal(''); readonly mediaPreviewUrl=signal(''); readonly mediaPreviewType=signal('');
  readonly dictating=signal(false); readonly recording=signal(false); readonly recordingUrl=signal(''); readonly voiceMessage=signal(''); readonly voiceLessonId=signal(''); readonly voiceUploading=signal(false);
  private recordingBlob:Blob|null=null;
  private recognition:any=null; private recorder:MediaRecorder|null=null; private recordingStream:MediaStream|null=null; private voiceSession=0;
  readonly rows=signal<Record<string,any>[]>([]); readonly total=signal<number|null>(null); readonly pages=signal(1);
  readonly loading=signal(false); readonly error=signal(''); readonly analytics=signal<any|null>(null);
  readonly from=signal(''); readonly to=signal('');
  readonly courseId=signal(''); readonly lessonReady=signal(false); readonly invoiceId=signal(''); readonly operationMessage=signal(''); readonly operationError=signal(false); readonly learnerDetail=signal<Record<string,any>|null>(null);
  readonly courseOptions=signal<Record<string,any>[]>([]);
  readonly learnerCourses=signal<any[]>([]); readonly learnerCoursesLoading=signal(false); readonly learnerCoursesError=signal('');
  readonly learnerCoursePage=signal(0); readonly learnerCoursePages=signal(1); readonly learnerCourseTotal=signal(0);
  readonly selectedAssessment=signal<Record<string,any>|null>(null); readonly questions=signal<Record<string,any>[]>([]); readonly questionPage=signal(0); readonly questionPages=signal(1); readonly questionTotal=signal(0);
  readonly confirmOpen=signal(false); readonly confirmMessage=signal(''); private confirmAction:(()=>void)|null=null;
  readonly dialogOpen=signal(false); readonly dialogTitle=signal(''); readonly dialogFields=signal<DialogField[]>([]); readonly savingDialog=signal(false);
  private dialogAction:((values:Record<string,string>)=>void)|null=null;
  readonly searchInput=new Subject<string>();
  private pageSizeKey(grid:string):string {return 'prouzal-grid-size:'+encodeURIComponent(this.auth.subject??'anonymous')+':'+grid;}
  private readPageSize(grid:string):number {try {const saved=Number(localStorage.getItem(this.pageSizeKey(grid)));return this.pageSizes.includes(saved)?saved:20;} catch {return 20;}}
  setPageSize(value:number):void {if(!this.pageSizes.includes(value))return;this.size.set(value);try {localStorage.setItem(this.pageSizeKey(this.key),String(value));} catch {return;}}
  setQuestionSize(value:number):void {if(!this.pageSizes.includes(value))return;this.questionSize.set(value);try {localStorage.setItem(this.pageSizeKey('questions'),String(value));} catch {return;}}
  rangeLabel(page:number,size:number,total:number|null):string {const count=total??0;return count===0?'نمایش ۰ از ۰':`نمایش ${page*size+1} تا ${Math.min((page+1)*size,count)} از ${count}`;}
  pageNumbers(page:number,pages:number):number[] {const start=Math.max(0,Math.min(page-2,pages-5));return Array.from({length:Math.min(5,pages)},(_,index)=>start+index);}
  goToPage(page:number):void {if(page<0||page>=this.pages())return;this.page.set(page);if(this.key==='lessons')this.loadLessons();else this.load();}
  resetFilters():void {this.searchInput.next('');this.query.set('');this.status.set('');this.page.set(0);if(this.key==='lessons')this.loadLessons();else this.load();}
  constructor(){
    this.destroyRef.onDestroy(()=>{this.closeMedia();this.closeVoice();});
    this.searchInput.pipe(debounceTime(350),distinctUntilChanged(),takeUntilDestroyed(this.destroyRef)).subscribe(value=>{this.query.set(value);this.page.set(0);if(this.key==='lessons')this.loadLessons();else this.load();});
    if(this.config().endpoint && this.key!=='analytics') this.load();
    if(this.key==='lessons') this.http.get<any>('/api/v1/admin/catalog/courses',{params:new HttpParams().set('size',100)}).pipe(catchError(()=>of(null)),takeUntilDestroyed(this.destroyRef)).subscribe(result=>this.courseOptions.set(result?.content??[]));
    if(this.key==='analytics'){const now=new Date();const before=new Date(now.getTime()-7*86400000);this.to.set(this.toLocal(now));this.from.set(this.toLocal(before));this.loadAnalytics();}
  }
  private mediaEndpoint(lesson:Record<string,any>):string {return '/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+encodeURIComponent(lesson['id'])+'/media';}
  openMedia(lesson:Record<string,any>):void {this.closeMedia();this.mediaLesson.set(lesson);this.loadMedia();}
  closeMedia():void {const url=this.mediaPreviewUrl();if(url)URL.revokeObjectURL(url);this.mediaPreviewUrl.set('');this.mediaPreviewType.set('');this.mediaLesson.set(null);this.mediaItems.set([]);this.mediaFile.set(null);this.mediaError.set('');}
  selectMedia(event:Event):void {this.mediaFile.set((event.target as HTMLInputElement).files?.[0]??null);this.mediaError.set('');}
  loadMedia():void {const lesson=this.mediaLesson();if(!lesson)return;this.http.get<any[]>(this.mediaEndpoint(lesson)).pipe(takeUntilDestroyed(this.destroyRef),catchError(()=>{this.mediaError.set('دریافت فهرست فایل‌ها ناموفق بود.');return of(null);})).subscribe(items=>{if(items && this.mediaLesson()===lesson)this.mediaItems.set(items);});}
  uploadMedia():void {const lesson=this.mediaLesson(),file=this.mediaFile();if(!lesson||!file||this.mediaBusy())return;if(file.size>100*1024*1024){this.mediaError.set('حجم فایل نباید بیشتر از ۱۰۰ مگابایت باشد.');return;}const data=new FormData();data.append('file',file);this.mediaBusy.set(true);this.mediaError.set('');this.http.post(this.mediaEndpoint(lesson),data).pipe(takeUntilDestroyed(this.destroyRef),catchError(e=>{if(this.mediaLesson()===lesson)this.mediaError.set(e?.status===415?'فرمت فایل پشتیبانی نمی‌شود.':'بارگذاری فایل ناموفق بود.');return of(null);})).subscribe(result=>{this.mediaBusy.set(false);if(result && this.mediaLesson()===lesson){this.mediaFile.set(null);this.loadMedia();}});}
  previewMedia(item:any):void {const lesson=this.mediaLesson();if(!lesson)return;this.mediaError.set('');this.http.get(this.mediaEndpoint(lesson)+'/'+encodeURIComponent(item.name),{responseType:'blob'}).pipe(takeUntilDestroyed(this.destroyRef),catchError(()=>{this.mediaError.set('دریافت فایل ناموفق بود.');return of(null);})).subscribe(blob=>{if(!blob||this.mediaLesson()!==lesson)return;const old=this.mediaPreviewUrl();if(old)URL.revokeObjectURL(old);this.mediaPreviewType.set(item.contentType);this.mediaPreviewUrl.set(URL.createObjectURL(blob));});}
  createInvoice():void {
    this.openDialog('ایجاد صورتحساب',[{key:'learnerSubject',label:'شناسه کاربر (Subject)',value:''},{key:'courseId',label:'شناسه دوره',value:''},{key:'description',label:'شرح صورتحساب',value:''},{key:'amount',label:'مبلغ',value:'',type:'number'},{key:'currency',label:'واحد پول (سه حرف بزرگ)',value:'USD'}],v=>{
      const amount=Number(v['amount']);if(!v['learnerSubject'].trim()||!v['courseId'].trim()||!v['description'].trim()||!Number.isFinite(amount)||amount<=0||! /^[A-Z]{3}$/.test(v['currency'])){this.dialogFailure('اطلاعات صورتحساب معتبر نیست؛ مبلغ مثبت و واحد پول سه حرف بزرگ باشد.');return;}
      this.http.post('/api/v1/admin/billing/invoices',{learnerSubject:v['learnerSubject'].trim(),courseId:v['courseId'].trim(),description:v['description'].trim(),amount,currency:v['currency']}).pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ایجاد صورتحساب ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.invoiceId.set((result as any)['id']??'');this.setOperation('صورتحساب با موفقیت ایجاد شد. شناسه آن در کادر عملیات قرار گرفت.',false);this.closeDialog();this.load();}});
    });
  }
  issueInvoice():void {const id=this.invoiceId().trim();if(!id){this.setOperation('ابتدا شناسه صورتحساب را وارد کنید.',true);return;}this.requestConfirmation('صورتحساب با شناسه «'+id+'» صادر شود؟',()=>{this.http.post('/api/v1/admin/billing/invoices/'+encodeURIComponent(id)+'/issue',{}).pipe(catchError(e=>{this.setOperation(e?.error?.message??'صدور صورتحساب ناموفق بود.',true);return of(null);})).subscribe(result=>{if(result){this.setOperation('صورتحساب صادر شد.',false);this.load();}});});}
  voidInvoice():void {const id=this.invoiceId().trim();if(!id){this.setOperation('ابتدا شناسه صورتحساب را وارد کنید.',true);return;}this.requestConfirmation('صورتحساب با شناسه «'+id+'» باطل شود؟ این عملیات وضعیت صورتحساب را تغییر می‌دهد.',()=>{this.http.post('/api/v1/admin/billing/invoices/'+encodeURIComponent(id)+'/void',{}).pipe(catchError(e=>{this.setOperation(e?.error?.message??'ابطال صورتحساب ناموفق بود.',true);return of(null);})).subscribe(result=>{if(result){this.setOperation('صورتحساب با موفقیت باطل شد.',false);this.load();}});});}
  private setOperation(message:string,isError:boolean):void {this.operationMessage.set(message);this.operationError.set(isError);}
  viewUser(row:Record<string,any>):void {this.loading.set(true);this.http.get<Record<string,any>>('/api/v1/admin/users/'+encodeURIComponent(row['id'])).pipe(catchError(e=>{this.error.set(e?.error?.message??'دریافت جزئیات هنرجو ناموفق بود.');return of(null);})).subscribe(result=>{this.loading.set(false);if(result){this.learnerDetail.set(result);this.learnerCoursePage.set(0);this.loadLearnerCourses();}});}
  loadLearnerCourses():void {const user=this.learnerDetail();if(!user)return;const id=user['id'];this.learnerCourses.set([]);this.learnerCoursesLoading.set(true);this.learnerCoursesError.set('');const params=new HttpParams().set('page',this.learnerCoursePage()).set('size',5);this.http.get<any>('/api/v1/admin/users/'+encodeURIComponent(id)+'/learning',{params}).pipe(takeUntilDestroyed(this.destroyRef),catchError(()=>{if(this.learnerDetail()?.['id']===id){this.learnerCoursesError.set('اطلاعات آموزشی دریافت نشد.');this.learnerCoursesLoading.set(false);}return of(null);})).subscribe(result=>{if(!result||this.learnerDetail()?.['id']!==id)return;this.learnerCourses.set(result.content??[]);this.learnerCoursePages.set(Math.max(1,result.totalPages??1));this.learnerCourseTotal.set(result.totalElements??0);this.learnerCoursesLoading.set(false);});}
  private requestConfirmation(message:string,action:()=>void):void {this.confirmMessage.set(message);this.confirmAction=action;this.confirmOpen.set(true);}
  cancelConfirmation():void {this.confirmOpen.set(false);this.confirmAction=null;}
  acceptConfirmation():void {const action=this.confirmAction;this.cancelConfirmation();action?.();}
  private openDialog(title:string,fields:DialogField[],action:(values:Record<string,string>)=>void):void { this.error.set('');this.dialogTitle.set(title);this.dialogFields.set(fields);this.dialogAction=action;this.dialogOpen.set(true); }
  closeDialog():void {this.closeVoice();this.dialogOpen.set(false);this.dialogAction=null;this.dialogFields.set([]);this.savingDialog.set(false);}
  toggleDictation():void {
    if(this.recognition){this.recognition.stop();return;}
    const Speech=(window as any).SpeechRecognition??(window as any).webkitSpeechRecognition;
    if(!Speech){this.voiceMessage.set('مرورگر شما تبدیل گفتار به متن را پشتیبانی نمی‌کند.');return;}
    const recognition=new Speech();this.recognition=recognition;recognition.lang='fa-IR';recognition.continuous=true;recognition.interimResults=false;this.voiceMessage.set('در حال شنیدن؛ متن را پس از پایان بررسی کنید.');
    recognition.onresult=(event:any)=>{for(let index=event.resultIndex;index<event.results.length;index++){if(event.results[index].isFinal){const current=this.dialogFields().find(field=>field.key==='body')?.value??'';this.setDialogValue('body',current+(current?' ':'')+event.results[index][0].transcript.trim());}}};
    recognition.onerror=()=>this.voiceMessage.set('تبدیل گفتار ناموفق بود؛ اجازه میکروفون و پشتیبانی مرورگر را بررسی کنید.');recognition.onend=()=>{if(this.recognition===recognition){this.recognition=null;this.dictating.set(false);}};
    try{recognition.start();this.dictating.set(true);}catch{this.recognition=null;this.voiceMessage.set('شروع تبدیل گفتار ناموفق بود.');}
  }
  async toggleRecording():Promise<void> {
    if(this.recorder?.state==='recording'){this.recorder.stop();return;}
    if(!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder==='undefined'){this.voiceMessage.set('ضبط صدا در این مرورگر پشتیبانی نمی‌شود.');return;}
    const session=++this.voiceSession;
    try{if(!MediaRecorder.isTypeSupported('audio/webm')){this.voiceMessage.set('این مرورگر ضبط صدای WebM را پشتیبانی نمی‌کند.');return;}const stream=await navigator.mediaDevices.getUserMedia({audio:true});if(session!==this.voiceSession || !this.dialogOpen()){stream.getTracks().forEach(track=>track.stop());return;}this.recordingStream=stream;const recorder=new MediaRecorder(stream,{mimeType:'audio/webm'});this.recorder=recorder;const chunks:Blob[]=[];recorder.ondataavailable=event=>{if(event.data.size)chunks.push(event.data);};recorder.onstop=()=>{stream.getTracks().forEach(track=>track.stop());if(this.recorder===recorder){this.recorder=null;this.recordingStream=null;this.recording.set(false);}if(session!==this.voiceSession)return;if(this.recordingUrl())URL.revokeObjectURL(this.recordingUrl());this.recordingBlob=new Blob(chunks,{type:'audio/webm'});this.recordingUrl.set(URL.createObjectURL(this.recordingBlob));};recorder.start();this.recording.set(true);this.voiceMessage.set('ضبط صدا آغاز شد.');}catch{this.recordingStream?.getTracks().forEach(track=>track.stop());this.recordingStream=null;this.voiceMessage.set('ضبط صدا آغاز نشد؛ اجازه میکروفون را بررسی کنید.');}
  }
  uploadRecording():void {const blob=this.recordingBlob,lessonId=this.voiceLessonId();if(!blob||!lessonId||this.voiceUploading())return;if(!blob.size||blob.size>100*1024*1024){this.voiceMessage.set('حجم صدا باید کمتر از ۱۰۰ مگابایت باشد.');return;}const data=new FormData();data.append('file',blob,'lesson-audio.webm');const session=this.voiceSession;this.voiceUploading.set(true);this.http.post(this.mediaEndpoint({id:lessonId}),data).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:()=>{this.voiceUploading.set(false);if(session===this.voiceSession)this.voiceMessage.set('صدا برای این درس روی سرور ذخیره شد.');},error:()=>{this.voiceUploading.set(false);if(session===this.voiceSession)this.voiceMessage.set('ذخیره صدا ناموفق بود؛ ارتباط سرور را بررسی کنید.');}});}
  private closeVoice():void {++this.voiceSession;if(this.recognition){this.recognition.abort();this.recognition=null;}this.dictating.set(false);if(this.recorder?.state==='recording')this.recorder.stop();this.recordingStream?.getTracks().forEach(track=>track.stop());this.recorder=null;this.recordingStream=null;this.recordingBlob=null;this.recording.set(false);if(this.recordingUrl())URL.revokeObjectURL(this.recordingUrl());this.recordingUrl.set('');this.voiceMessage.set('');this.voiceLessonId.set('');}
  setDialogValue(key:string,value:string):void {this.dialogFields.update(fields=>fields.map(field=>field.key===key?{...field,value}:field));}
  submitDialog():void {if(this.savingDialog())return;const values=Object.fromEntries(this.dialogFields().map(field=>[field.key,field.value]));if(this.dialogFields().some(field=>(field.key==='title'||field.key==='slug'||field.key==='prompt')&&!field.value.trim())){this.dialogFailure('فیلدهای ضروری را تکمیل کنید.');return;}const action=this.dialogAction;if(!action)return;this.savingDialog.set(true);action(values);}
  private dialogFailure(message:string):void {this.error.set(message);this.savingDialog.set(false);}
  createAssessment():void {
    this.openDialog('ایجاد آزمون',[{key:'courseId',label:'شناسه دوره',value:''},{key:'title',label:'عنوان آزمون',value:''},{key:'description',label:'توضیحات',value:'',type:'textarea'},{key:'passingScorePercent',label:'درصد نمره قبولی',value:'60',type:'number'},{key:'maxAttempts',label:'حداکثر دفعات مجاز',value:'1',type:'number'},{key:'durationMinutes',label:'مدت آزمون به دقیقه (۰=نامحدود، حداکثر ۴۸۰)',value:'0',type:'number'}],v=>{
      const pass=Number(v['passingScorePercent']),attempts=Number(v['maxAttempts']),duration=Number(v['durationMinutes']);
      if(!v['courseId'].trim()||!Number.isInteger(pass)||pass<0||pass>100||!Number.isInteger(attempts)||attempts<0||!Number.isInteger(duration)||duration<0||duration>480){this.dialogFailure('شناسه دوره و مقادیر معتبر را وارد کنید؛ مدت آزمون باید بین صفر تا ۴۸۰ دقیقه باشد.');return;}
      this.http.post('/api/v1/admin/assessments/courses/'+encodeURIComponent(v['courseId'].trim()),{title:v['title'].trim(),description:v['description'],passingScorePercent:pass,maxAttempts:attempts,durationMinutes:duration}).pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ایجاد آزمون ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});
    });
  }
  editAssessment(row:Record<string,any>):void {
    this.openDialog('ویرایش آزمون',[{key:'title',label:'عنوان آزمون',value:row['title']??''},{key:'description',label:'توضیحات',value:row['description']??'',type:'textarea'},{key:'passingScorePercent',label:'درصد نمره قبولی',value:String(row['passingScorePercent']??60),type:'number'},{key:'maxAttempts',label:'حداکثر دفعات مجاز',value:String(row['maxAttempts']??1),type:'number'},{key:'durationMinutes',label:'مدت آزمون به دقیقه (۰=نامحدود، حداکثر ۴۸۰)',value:String(row['durationMinutes']??0),type:'number'}],v=>{
      const pass=Number(v['passingScorePercent']),attempts=Number(v['maxAttempts']),duration=Number(v['durationMinutes']);if(!Number.isInteger(pass)||pass<0||pass>100||!Number.isInteger(attempts)||attempts<0||!Number.isInteger(duration)||duration<0||duration>480){this.dialogFailure('مقادیر واردشده معتبر نیستند؛ مدت آزمون باید بین صفر تا ۴۸۰ دقیقه باشد.');return;}
      this.http.put('/api/v1/admin/assessments/'+row['id'],{title:v['title'].trim(),description:v['description'],passingScorePercent:pass,maxAttempts:attempts,durationMinutes:duration}).pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ویرایش آزمون ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});
    });
  }
  publishAssessment(row:Record<string,any>):void {
    this.requestConfirmation('آزمون منتشر شود؟',()=>{
    this.http.post('/api/v1/admin/assessments/'+row['id']+'/publish',{}).pipe(catchError(e=>{this.error.set(e?.error?.message??'انتشار آزمون ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});});
  }
  archiveAssessment(row:Record<string,any>):void {
    this.requestConfirmation('آزمون «'+row['title']+'» بایگانی شود؟',()=>{
    this.http.delete('/api/v1/admin/assessments/'+row['id']).pipe(catchError(e=>{this.error.set(e?.error?.message??'بایگانی آزمون ناموفق بود.');return EMPTY;})).subscribe(()=>this.load());});
  }
  openQuestions(row:Record<string,any>):void {this.selectedAssessment.set(row);this.questionPage.set(0);this.loadQuestions();}
  closeQuestions():void {this.selectedAssessment.set(null);this.questions.set([]);this.error.set('');this.load();}
  loadQuestions():void {
    const assessment=this.selectedAssessment();if(!assessment)return;
    this.loading.set(true);this.error.set('');
    const params=new HttpParams().set('page',this.questionPage()).set('size',this.questionSize());
    this.http.get<any>('/api/v1/admin/assessments/'+assessment['id']+'/questions',{params}).pipe(catchError(e=>{this.error.set(e?.error?.message??'دریافت سؤال‌ها ناموفق بود.');return of(null);})).subscribe(result=>{
      this.loading.set(false);if(!result)return;this.questions.set(result.content??[]);this.questionTotal.set(result.totalElements??0);this.questionPages.set(Math.max(1,result.totalPages??1));
    });
  }
  private questionPayload(existing?:Record<string,any>):void {
    const oldOptions=(existing?.['options']??[]).map((o:Record<string,any>)=>o['text']+'|'+(o['correct']?'true':'false')).join('\n');
    this.openDialog(existing?'ویرایش سؤال':'ایجاد سؤال',[{key:'prompt',label:'متن سؤال',value:existing?.['prompt']??'',type:'textarea'},{key:'type',label:'نوع سؤال',value:existing?.['type']??'SINGLE_CHOICE',type:'select',options:['SINGLE_CHOICE','MULTIPLE_CHOICE','TRUE_FALSE']},{key:'points',label:'امتیاز',value:String(existing?.['points']??1),type:'number'},{key:'order',label:'ترتیب',value:String(existing?.['order']??(this.questionTotal()+1)),type:'number'},{key:'options',label:'گزینه‌ها؛ هر خط: متن گزینه|true یا متن گزینه|false',value:oldOptions||'گزینه اول|true\nگزینه دوم|false',type:'textarea'}],v=>{
      const points=Number(v['points']),order=Number(v['order']);if(!Number.isInteger(points)||points<=0||!Number.isInteger(order)||order<=0){this.dialogFailure('امتیاز و ترتیب باید عدد صحیح مثبت باشند.');return;}
      const options=v['options'].split('\n').map((line,i)=>{const parts=line.split('|');return {text:(parts[0]??'').trim(),correct:(parts[1]??'false').trim().toLowerCase()==='true',order:i+1};}).filter(o=>o.text);
      if(!options.length){this.dialogFailure('حداقل یک گزینه معتبر وارد کنید.');return;}
      const payload={prompt:v['prompt'].trim(),type:v['type'],points,order,options};const assessment=this.selectedAssessment();if(!assessment)return;
      const request=existing?this.http.put('/api/v1/admin/assessments/'+assessment['id']+'/questions/'+existing['id'],payload):this.http.post('/api/v1/admin/assessments/'+assessment['id']+'/questions',payload);
      request.pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ذخیره سؤال ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.loadQuestions();}});
    });
  }
  createQuestion():void {if(this.selectedAssessment())this.questionPayload();}
  editQuestion(question:Record<string,any>):void {this.questionPayload(question);}
  deleteQuestion(question:Record<string,any>):void {
    const assessment=this.selectedAssessment();if(!assessment)return;this.requestConfirmation('این سؤال حذف شود؟',()=>{
    this.http.delete('/api/v1/admin/assessments/'+assessment['id']+'/questions/'+question['id']).pipe(catchError(e=>{this.error.set(e?.error?.message??'حذف سؤال ناموفق بود.');return EMPTY;})).subscribe(()=>this.loadQuestions());});
  }
  loadLessons():void {
    const course=this.courseId().trim();if(!course){this.error.set('شناسه دوره را وارد کنید.');return;}
    this.lessonReady.set(true);this.loading.set(true);this.error.set('');
    let params=new HttpParams().set('page',this.page()).set('size',this.size());
    if(this.query().trim())params=params.set('q',this.query().trim());
    if(this.status())params=params.set('status',this.status());
    this.http.get<any>('/api/v1/admin/courses/'+encodeURIComponent(course)+'/lessons',{params}).pipe(takeUntilDestroyed(this.destroyRef),catchError(e=>{this.error.set(e?.status===404?'دوره پیدا نشد یا شناسه آن معتبر نیست.':e?.status===403?'دسترسی مدیریتی مجاز نیست.':'دریافت درس‌ها ناموفق بود.');return of(null);})).subscribe(result=>{
      this.loading.set(false);if(!result)return;this.rows.set(result.items??[]);this.total.set(result.totalElements??0);this.pages.set(Math.max(1,result.totalPages??1));
    });
  }
  createLesson():void {
    this.openDialog('ایجاد درس',[{key:'title',label:'عنوان درس',value:''},{key:'slug',label:'شناسه لاتین',value:''},{key:'summary',label:'خلاصه',value:'',type:'textarea'},{key:'body',label:'متن درس',value:'',type:'textarea'},{key:'order',label:'ترتیب',value:'1',type:'number'}],v=>{
      const order=Number(v['order']);if(!Number.isInteger(order)||order<1){this.dialogFailure('ترتیب درس باید عدد صحیح مثبت باشد.');return;}
      this.http.post('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons',{title:v['title'].trim(),slug:v['slug'].trim(),summary:v['summary'],body:v['body'],order}).pipe(catchError(e=>{this.dialogFailure(e?.status===409?'شناسه درس تکراری است.':'ایجاد درس ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.loadLessons();}});
    });
  }
  editLesson(row:Record<string,any>):void {
    this.voiceLessonId.set(row['id']);
    this.openDialog('ویرایش درس',[{key:'title',label:'عنوان درس',value:row['title']??''},{key:'slug',label:'شناسه لاتین',value:row['slug']??''},{key:'summary',label:'خلاصه',value:row['summary']??'',type:'textarea'},{key:'body',label:'متن درس',value:row['body']??'',type:'textarea'},{key:'order',label:'ترتیب',value:String(row['order']??1),type:'number'}],v=>{
      const order=Number(v['order']);if(!Number.isInteger(order)||order<1){this.dialogFailure('ترتیب درس باید عدد صحیح مثبت باشد.');return;}
      this.http.put('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id'],{title:v['title'].trim(),slug:v['slug'].trim(),summary:v['summary'],body:v['body'],order}).pipe(catchError(e=>{this.dialogFailure('ویرایش درس ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.loadLessons();}});
    });
  }
  changeLessonStatus(row:Record<string,any>,status:string):void {
    this.requestConfirmation('وضعیت درس تغییر کند؟',()=>{
    const params=new HttpParams().set('status',status);
    this.http.patch('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id']+'/status',null,{params}).pipe(catchError(e=>{this.error.set('تغییر وضعیت درس ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.loadLessons();}});});
  }
  archiveLesson(row:Record<string,any>):void {
    this.requestConfirmation('درس «'+row['title']+'» بایگانی شود؟',()=>{
    this.http.delete('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id']).pipe(catchError(e=>{this.error.set('بایگانی درس ناموفق بود.');return EMPTY;})).subscribe(()=>this.loadLessons());});
  }
  createCourse():void {
    this.openDialog('ایجاد دوره',[{key:'title',label:'عنوان دوره',value:''},{key:'slug',label:'شناسه لاتین',value:''},{key:'summary',label:'توضیحات دوره',value:'',type:'textarea'}],v=>{
      this.http.post(this.config().endpoint!,{title:v['title'].trim(),slug:v['slug'].trim(),summary:v['summary']}).pipe(catchError(e=>{this.dialogFailure(e?.status===409?'این شناسه قبلاً ثبت شده است.':'ایجاد دوره ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});
    });
  }
  editCourse(row:Record<string,any>):void {
    this.openDialog('ویرایش دوره',[{key:'title',label:'عنوان دوره',value:row['title']??''},{key:'slug',label:'شناسه لاتین',value:row['slug']??''},{key:'summary',label:'توضیحات دوره',value:row['summary']??'',type:'textarea'}],v=>{
      this.http.put(this.config().endpoint+'/'+row['id'],{title:v['title'].trim(),slug:v['slug'].trim(),summary:v['summary']}).pipe(catchError(e=>{this.dialogFailure('ویرایش دوره ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});
    });
  }
  changeCourseStatus(row:Record<string,any>,status:string):void { this.requestConfirmation('وضعیت دوره تغییر کند؟',()=>{ this.http.patch(this.config().endpoint+'/'+row['id']+'/status',{status}).pipe(catchError(e=>{this.error.set('تغییر وضعیت دوره ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});}); }
  archiveCourse(row:Record<string,any>):void { this.requestConfirmation('دوره «'+row['title']+'» بایگانی شود؟',()=>{ this.http.delete(this.config().endpoint+'/'+row['id']).pipe(catchError(e=>{this.error.set('بایگانی دوره ناموفق بود.');return EMPTY;})).subscribe(()=>this.load());}); }
  toggleUser(row:Record<string,any>):void { const status=row['status']==='ACTIVE'?'SUSPENDED':'ACTIVE'; this.requestConfirmation(status==='SUSPENDED'?'این حساب تعلیق شود؟':'این حساب دوباره فعال شود؟',()=>{ this.http.patch(this.config().endpoint+'/'+row['id']+'/status',{status}).pipe(catchError(e=>{this.error.set('تغییر وضعیت کاربر ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});}); }
  retryNotification(row:Record<string,any>):void {
    if(row['status']!=='FAILED')return;
    this.requestConfirmation('ارسال مجدد اعلان ناموفق انجام شود؟ تعداد تلاش‌های قبلی حفظ می‌شود.',()=>{
      this.http.post<void>('/api/v1/admin/lists/notifications/'+encodeURIComponent(row['id'])+'/retry',{})
        .pipe(catchError(e=>{this.error.set(e?.status===409?'این اعلان در حال ارسال یا دارای تلاش زمان‌بندی‌شده است.':'ارسال مجدد اعلان ناموفق بود.');return EMPTY;}))
        .subscribe(()=>this.load());
    });
  }
  load():void {
    const cfg=this.config(); if(!cfg.endpoint)return;
    this.loading.set(true);this.error.set('');
    let params=new HttpParams().set('page',this.page()).set('size',this.size());
    if(this.query().trim())params=params.set('q',this.query().trim());
    if(this.status())params=params.set('status',this.status());
    this.http.get<any>(cfg.endpoint,{params}).pipe(takeUntilDestroyed(this.destroyRef),catchError(e=>{this.error.set(e?.status===401||e?.status===403?'دسترسی مجاز نیست؛ ورود و نقش ADMIN را بررسی کنید.':e?.status===0?'ارتباط با سرور برقرار نشد؛ نشانی API و در دسترس بودن بک‌اند را بررسی کنید.':e?.error?.message??'خطای نامشخص در دریافت اطلاعات.');return of(null);})).subscribe(result=>{
      this.loading.set(false);if(!result)return;
      this.rows.set(result[cfg.collection??'content']??[]);this.total.set(result.totalElements??0);this.pages.set(Math.max(1,result.totalPages??1));
    });
  }
  loadAnalytics():void {
    const start=this.from(),end=this.to();if(!start||!end){this.error.set('بازه زمانی را کامل انتخاب کنید.');return;}
    const params=new HttpParams().set('from',new Date(start).toISOString()).set('to',new Date(end).toISOString());
    this.loading.set(true);this.error.set('');
    this.http.get<any>(this.config().endpoint!,{params}).pipe(takeUntilDestroyed(this.destroyRef),catchError(e=>{this.error.set(e?.status===401||e?.status===403?'دسترسی مجاز نیست؛ ورود و نقش ADMIN را بررسی کنید.':'گزارش دریافت نشد؛ اتصال API را بررسی کنید.');return of(null);})).subscribe(result=>{this.loading.set(false);if(result)this.analytics.set(result);});
  }
  statusLabel(value:string):string{return ({DRAFT:'پیش‌نویس',PUBLISHED:'منتشرشده',ARCHIVED:'بایگانی',ACTIVE:'فعال',SUSPENDED:'تعلیق‌شده',COMPLETED:'تکمیل‌شده',CANCELLED:'لغوشده',PENDING:'در انتظار',SENT:'ارسال‌شده',FAILED:'ناموفق',READ:'خوانده‌شده',ISSUED:'صادرشده',PAID:'پرداخت‌شده',VOID:'باطل‌شده'} as Record<string,string>)[value]??value??'—';}
  formatValue(value:any):string {if(value===null || value===undefined || value==='')return '—';if(typeof value==='string' && /^\d{4}-\d\d-\d\dT/.test(value))return new Intl.DateTimeFormat('fa-IR',{dateStyle:'medium'}).format(new Date(value));return String(value);}
  private toLocal(date:Date):string {const offset=date.getTimezoneOffset();return new Date(date.getTime()-offset*60000).toISOString().slice(0,16);}
}
