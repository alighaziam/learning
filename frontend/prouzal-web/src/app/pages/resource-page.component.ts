import { CommonModule } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { debounceTime, distinctUntilChanged, Subject, switchMap, catchError, of } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

type ResourceKey = 'courses' | 'learners' | 'lessons' | 'enrollments' | 'assessments' | 'billing' | 'analytics' | 'notifications';
interface Column { key: string; label: string; }
interface DialogField { key:string; label:string; value:string; type?:'text'|'number'|'textarea'|'select'; options?:string[]; }
interface ResourceConfig { title: string; subtitle: string; endpoint?: string; collection?: 'content'|'items'; columns: Column[]; searchable?: boolean; statuses?: string[]; unavailable?: string; }

const RESOURCES: Record<ResourceKey, ResourceConfig> = {
  courses: { title:'مدیریت دوره‌ها', subtitle:'دوره‌های آموزشی را جست‌وجو و وضعیت انتشار آن‌ها را مدیریت کنید.', endpoint:'/api/v1/admin/catalog/courses', collection:'content', searchable:true, statuses:['DRAFT','PUBLISHED','ARCHIVED'], columns:[{key:'title',label:'عنوان دوره'},{key:'slug',label:'شناسه'},{key:'status',label:'وضعیت'},{key:'createdAt',label:'تاریخ ایجاد'}] },
  learners: { title:'مدیریت هنرجویان', subtitle:'کاربران ثبت‌شده و وضعیت حساب آن‌ها.', endpoint:'/api/v1/admin/users', collection:'items', searchable:true, statuses:['ACTIVE','SUSPENDED'], columns:[{key:'displayName',label:'نام هنرجو'},{key:'email',label:'ایمیل'},{key:'status',label:'وضعیت'},{key:'createdAt',label:'تاریخ عضویت'}] },
  assessments: { title:'مدیریت آزمون‌ها', subtitle:'آزمون‌ها و وضعیت انتشار آن‌ها.', endpoint:'/api/v1/admin/assessments', collection:'content', searchable:true, statuses:['DRAFT','PUBLISHED','ARCHIVED'], columns:[{key:'title',label:'عنوان آزمون'},{key:'courseId',label:'شناسه دوره'},{key:'status',label:'وضعیت'},{key:'updatedAt',label:'آخرین بروزرسانی'}] },
  lessons: { title:'محتوای آموزشی', subtitle:'برای مشاهده درس‌ها، شناسه دوره را وارد کنید.', columns:[], unavailable:'فهرست درس‌ها به شناسه دوره نیاز دارد؛ API درس‌ها در مسیر هر دوره ارائه شده است.' },
  enrollments: { title:'ثبت‌نام‌های آموزشی', subtitle:'ثبت‌نام‌های حساب کاربری.', columns:[], unavailable:'API ثبت‌نام فعلی فقط اطلاعات هنرجوی واردشده را برمی‌گرداند؛ این صفحه مدیریتی هنوز API فهرست سراسری ندارد.' },
  billing: { title:'امور مالی و صورتحساب', subtitle:'مدیریت صورتحساب‌ها.', columns:[], unavailable:'در بک‌اند فعلی API مدیریتی ایجاد، صدور و ابطال صورتحساب وجود دارد؛ فهرست و جست‌وجوی صورتحساب هنوز ارائه نشده است.' },
  analytics: { title:'گزارش‌ها و تحلیل‌ها', subtitle:'آمار رویدادهای ثبت‌شده در بازه زمانی انتخابی.', endpoint:'/api/v1/admin/analytics/events', columns:[], unavailable:'برای گزارش رویدادها بازه زمانی انتخاب کنید.' },
  notifications: { title:'اعلان‌ها', subtitle:'وضعیت درخواست‌های ارسال اعلان.', columns:[], unavailable:'API مدیریتی فهرست اعلان‌ها هنوز در بک‌اند ارائه نشده است.' }
};

@Component({
  selector:'pz-resource-page',
  standalone:true,
  imports:[CommonModule],
  template: `
    <div class="page-heading">
      <div><div class="eyebrow">فضای مدیریت / {{ config().title }}</div><h1>{{ config().title }}</h1><p>{{ config().subtitle }}</p></div>
      <div class="heading-actions">@if (total() !== null) { <span class="record-count">{{ total() }} رکورد</span> } @if(key==='courses'){<button class="btn btn-primary" (click)="createCourse()">＋ ایجاد دوره جدید</button>}</div>
    </div>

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
            }
            <div class="dialog-actions"><button type="button" class="btn btn-quiet" [disabled]="savingDialog()" (click)="closeDialog()">انصراف</button><button type="submit" class="btn btn-primary" [disabled]="savingDialog()">{{savingDialog()?'در حال ذخیره…':'ذخیره'}}</button></div>
          </form>
        </section>
      </div>
    }
    @if (key === 'lessons') {
      <section class="panel lesson-filter">
        <label>شناسه دوره <input [value]="courseId()" (input)="courseId.set($any($event.target).value)" placeholder="شناسه دوره را وارد کنید" /></label>
        <button class="btn btn-primary" (click)="loadLessons()">نمایش درس‌ها</button>
        @if (lessonReady()) { <button class="btn btn-quiet" (click)="createLesson()">＋ ایجاد درس</button> }
      </section>
      @if (lessonReady()) {
        <section class="panel resource-panel">
          <div class="resource-toolbar">
            <label class="resource-search"><span>⌕</span><input [value]="query()" (input)="searchInput.next($any($event.target).value)" placeholder="جست‌وجوی عنوان درس..." /></label>
            <div class="toolbar-actions">
              <select [value]="status()" (change)="status.set($any($event.target).value);page.set(0);loadLessons()"><option value="">همه وضعیت‌ها</option><option value="DRAFT">پیش‌نویس</option><option value="PUBLISHED">منتشرشده</option><option value="ARCHIVED">بایگانی</option></select>
              <select [value]="size()" (change)="size.set(+$any($event.target).value);page.set(0);loadLessons()"><option [value]="10">۱۰ در صفحه</option><option [value]="20">۲۰ در صفحه</option><option [value]="50">۵۰ در صفحه</option></select>
            </div>
          </div>
          @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت درس‌ها...</div> }
          @if (error()) { <div class="state-panel error-state"><strong>عملیات ناموفق بود</strong><p>{{error()}}</p><button class="btn btn-quiet" (click)="loadLessons()">تلاش دوباره</button></div> }
          @if (!loading() && !error()) {
            <div class="table-scroll"><table><thead><tr><th>عنوان درس</th><th>شناسه</th><th>ترتیب</th><th>وضعیت</th><th>عملیات</th></tr></thead><tbody>
              @for (row of rows(); track row['id']) { <tr><td>{{row['title']}}</td><td>{{row['slug']}}</td><td>{{row['order']}}</td><td><span class="status-pill" [class.success]="row['status']==='PUBLISHED'" [class.warning]="row['status']==='DRAFT'">{{statusLabel(row['status'])}}</span></td><td><div class="row-actions"><button class="table-action" (click)="editLesson(row)">ویرایش</button>@if(row['status']==='DRAFT'){<button class="table-action positive" (click)="changeLessonStatus(row,'PUBLISHED')">انتشار</button>}@if(row['status']==='PUBLISHED'){<button class="table-action" (click)="changeLessonStatus(row,'DRAFT')">پیش‌نویس</button>}<button class="table-action danger" (click)="archiveLesson(row)">بایگانی</button></div></td></tr> }
              @empty { <tr><td colspan="5" class="empty-state">برای این دوره درسی ثبت نشده است.</td></tr> }
            </tbody></table></div>
            <div class="table-pagination"><span>صفحه {{page()+1}} از {{pages()}} · مجموع {{total()}} درس</span><div><button [disabled]="page()===0" (click)="page.set(page()-1);loadLessons()">قبلی</button><button class="current-page">{{page()+1}}</button><button [disabled]="page()+1>=pages()" (click)="page.set(page()+1);loadLessons()">بعدی</button></div></div>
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
              <select [value]="size()" (change)="size.set(+$any($event.target).value);page.set(0);load()"><option [value]="10">۱۰ در صفحه</option><option [value]="20">۲۰ در صفحه</option><option [value]="50">۵۰ در صفحه</option></select>
              <button class="btn btn-primary" (click)="createAssessment()">＋ ایجاد آزمون</button>
            </div>
          </div>
          @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت آزمون‌ها...</div> }
          @if (error()) { <div class="state-panel error-state"><strong>عملیات ناموفق بود</strong><p>{{error()}}</p><button class="btn btn-quiet" (click)="load()">تلاش دوباره</button></div> }
          @if (!loading() && !error()) {
            <div class="table-scroll"><table><thead><tr><th>عنوان آزمون</th><th>شناسه دوره</th><th>نمره قبولی</th><th>وضعیت</th><th>عملیات</th></tr></thead><tbody>
              @for (row of rows(); track row['id']) { <tr><td>{{row['title']}}</td><td>{{row['courseId']}}</td><td>{{row['passingScorePercent']}}٪</td><td><span class="status-pill" [class.success]="row['status']==='PUBLISHED'" [class.warning]="row['status']==='DRAFT'">{{statusLabel(row['status'])}}</span></td><td><div class="row-actions"><button class="table-action" (click)="openQuestions(row)">سؤال‌ها</button><button class="table-action" (click)="editAssessment(row)">ویرایش</button>@if(row['status']==='DRAFT'){<button class="table-action positive" (click)="publishAssessment(row)">انتشار</button>}<button class="table-action danger" (click)="archiveAssessment(row)">بایگانی</button></div></td></tr> }
              @empty { <tr><td colspan="5" class="empty-state">آزمونی ثبت نشده است.</td></tr> }
            </tbody></table></div>
            <div class="table-pagination"><span>صفحه {{page()+1}} از {{pages()}} · مجموع {{total()}} آزمون</span><div><button [disabled]="page()===0" (click)="page.set(page()-1);load()">قبلی</button><button class="current-page">{{page()+1}}</button><button [disabled]="page()+1>=pages()" (click)="page.set(page()+1);load()">بعدی</button></div></div>
          }
        </section>
      } @else {
        <section class="panel resource-panel">
          <div class="resource-toolbar"><div><h2>{{selectedAssessment()?.['title']}}</h2><p>مدیریت سؤال‌های این آزمون</p></div><div class="toolbar-actions"><button class="btn btn-quiet" (click)="closeQuestions()">بازگشت به آزمون‌ها</button><button class="btn btn-primary" (click)="createQuestion()">＋ افزودن سؤال</button></div></div>
          @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت سؤال‌ها...</div> }
          @if (error()) { <div class="state-panel error-state"><p>{{error()}}</p><button class="btn btn-quiet" (click)="loadQuestions()">تلاش دوباره</button></div> }
          @if (!loading() && !error()) {
            <div class="table-scroll"><table><thead><tr><th>متن سؤال</th><th>نوع</th><th>امتیاز</th><th>ترتیب</th><th>گزینه‌ها</th><th>عملیات</th></tr></thead><tbody>
              @for (question of questions(); track question['id']) { <tr><td>{{question['prompt']}}</td><td>{{question['type']}}</td><td>{{question['points']}}</td><td>{{question['order']}}</td><td>{{question['options']?.length ?? 0}}</td><td><div class="row-actions"><button class="table-action" (click)="editQuestion(question)">ویرایش</button><button class="table-action danger" (click)="deleteQuestion(question)">حذف</button></div></td></tr> }
              @empty { <tr><td colspan="6" class="empty-state">برای این آزمون سؤالی ثبت نشده است.</td></tr> }
            </tbody></table></div>
            <div class="table-pagination"><span>صفحه {{questionPage()+1}} از {{questionPages()}} · مجموع {{questionTotal()}} سؤال</span><div><button [disabled]="questionPage()===0" (click)="questionPage.set(questionPage()-1);loadQuestions()">قبلی</button><button class="current-page">{{questionPage()+1}}</button><button [disabled]="questionPage()+1>=questionPages()" (click)="questionPage.set(questionPage()+1);loadQuestions()">بعدی</button></div></div>
          }
        </section>
      }
    } @else if (key === 'billing') {
      <section class="panel resource-panel billing-actions">
        <div class="resource-toolbar"><div><h2>عملیات صورتحساب</h2><p>ایجاد، صدور یا ابطال صورتحساب از طریق API مدیریتی</p></div><button class="btn btn-primary" (click)="createInvoice()">＋ ایجاد صورتحساب</button></div>
        <div class="billing-id-row"><label>شناسه صورتحساب <input [value]="invoiceId()" (input)="invoiceId.set($any($event.target).value)" placeholder="شناسه صورتحساب موجود"/></label><div class="toolbar-actions"><button class="btn btn-primary" (click)="issueInvoice()">صدور صورتحساب</button><button class="btn btn-danger" (click)="voidInvoice()">ابطال صورتحساب</button></div></div>
        <p class="operation-feedback" [class.error-state]="operationError()" [class.success-state]="!operationError()" [hidden]="!operationMessage()">{{operationMessage()}}</p>
        <p class="muted-note">در نسخه فعلی بک‌اند، API فهرست سراسری صورتحساب‌ها وجود ندارد؛ بنابراین این بخش فقط عملیات مدیریتی پشتیبانی‌شده را اجرا می‌کند و فهرست ساختگی نمایش نمی‌دهد.</p>
      </section>
    } @else if (key === 'analytics') {
      <section class="panel analytics-filter">
        <label>از تاریخ <input type="datetime-local" [value]="from()" (input)="from.set($any($event.target).value)" /></label>
        <label>تا تاریخ <input type="datetime-local" [value]="to()" (input)="to.set($any($event.target).value)" /></label>
        <button class="btn btn-primary" (click)="loadAnalytics()">دریافت گزارش</button>
      </section>
      @if (analytics(); as report) {
        <section class="stats-grid analytics-stats">
          <article class="stat-card"><div class="stat-top">کل رویدادها</div><strong>{{ report.totalEvents ?? 0 }}</strong></article>
          @for (item of report.eventsByType ?? []; track item.eventType) {
            <article class="stat-card"><div class="stat-top">{{ item.eventType }}</div><strong>{{ item.count }}</strong></article>
          }
        </section>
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
            <select [value]="size()" (change)="size.set(+$any($event.target).value); page.set(0); load()"><option [value]="10">۱۰ در صفحه</option><option [value]="20">۲۰ در صفحه</option><option [value]="50">۵۰ در صفحه</option></select>
            <button class="btn btn-quiet" (click)="load()">↻ بروزرسانی</button>
          </div>
        </div>
        @if (loading()) { <div class="state-panel"><span class="spinner"></span> در حال دریافت اطلاعات از سرور...</div> }
        @if (error()) { <div class="state-panel error-state"><strong>دریافت اطلاعات ناموفق بود</strong><p>{{ error() }}</p><button class="btn btn-quiet" (click)="load()">تلاش دوباره</button></div> }
        @if (!loading() && !error()) {
          <div class="table-scroll"><table><thead><tr>@for (column of config().columns; track column.key) { <th>{{ column.label }}</th> } @if(key==='courses'||key==='learners'){<th>عملیات</th>}</tr></thead>
            <tbody>@for (row of rows(); track row['id']) { <tr>@for (column of config().columns; track column.key) { <td>@if(column.key === 'status'){<span class="status-pill" [class.success]="row[column.key] === 'PUBLISHED' || row[column.key] === 'ACTIVE'" [class.warning]="row[column.key] === 'DRAFT' || row[column.key] === 'SUSPENDED'">{{ statusLabel(row[column.key]) }}</span>} @else { {{ formatValue(row[column.key]) }} }</td> } @if(key==='courses'){<td><div class="row-actions"><button class="table-action" (click)="editCourse(row)">ویرایش</button>@if(row['status']==='DRAFT'){<button class="table-action positive" (click)="changeCourseStatus(row,'PUBLISHED')">انتشار</button>}@if(row['status']==='PUBLISHED'){<button class="table-action" (click)="changeCourseStatus(row,'DRAFT')">پیش‌نویس</button>}<button class="table-action danger" (click)="archiveCourse(row)">بایگانی</button></div></td>} @if(key==='learners'){<td><div class="row-actions"><button class="table-action" (click)="viewUser(row)">جزئیات</button><button class="table-action" (click)="toggleUser(row)">{{row['status']==='ACTIVE'?'تعلیق':'فعال‌سازی'}}</button></div></td>}</tr> }
            @empty { <tr><td class="empty-state" [attr.colspan]="config().columns.length">داده‌ای برای نمایش وجود ندارد.</td></tr> }</tbody>
          </table></div>
          <div class="table-pagination"><span>صفحه {{ page()+1 }} از {{ pages() }} · مجموع {{ total() }} رکورد</span><div><button [disabled]="page()===0" (click)="page.set(page()-1);load()">قبلی</button><button class="current-page">{{ page()+1 }}</button><button [disabled]="page()+1>=pages()" (click)="page.set(page()+1);load()">بعدی</button></div></div>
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
  private readonly destroyRef=inject(DestroyRef);
  readonly key=this.route.snapshot.data['key'] as ResourceKey;
  readonly config=computed(()=>RESOURCES[this.key] ?? RESOURCES.courses);
  readonly query=signal(''); readonly status=signal(''); readonly page=signal(0); readonly size=signal(20);
  readonly rows=signal<Record<string,any>[]>([]); readonly total=signal<number|null>(null); readonly pages=signal(1);
  readonly loading=signal(false); readonly error=signal(''); readonly analytics=signal<any|null>(null);
  readonly from=signal(''); readonly to=signal('');
  readonly courseId=signal(''); readonly lessonReady=signal(false); readonly invoiceId=signal(''); readonly operationMessage=signal(''); readonly operationError=signal(false); readonly learnerDetail=signal<Record<string,any>|null>(null);
  readonly selectedAssessment=signal<Record<string,any>|null>(null); readonly questions=signal<Record<string,any>[]>([]); readonly questionPage=signal(0); readonly questionPages=signal(1); readonly questionTotal=signal(0);
  readonly confirmOpen=signal(false); readonly confirmMessage=signal(''); private confirmAction:(()=>void)|null=null;
  readonly dialogOpen=signal(false); readonly dialogTitle=signal(''); readonly dialogFields=signal<DialogField[]>([]); readonly savingDialog=signal(false);
  private dialogAction:((values:Record<string,string>)=>void)|null=null;
  readonly searchInput=new Subject<string>();
  constructor(){
    this.searchInput.pipe(debounceTime(350),distinctUntilChanged(),takeUntilDestroyed(this.destroyRef)).subscribe(value=>{this.query.set(value);this.page.set(0);if(this.key==='lessons')this.loadLessons();else this.load();});
    if(this.config().endpoint && this.key!=='analytics') this.load();
    if(this.key==='analytics'){const now=new Date();const before=new Date(now.getTime()-7*86400000);this.to.set(this.toLocal(now));this.from.set(this.toLocal(before));}
  }
  createInvoice():void {
    this.openDialog('ایجاد صورتحساب',[{key:'learnerSubject',label:'شناسه کاربر (Subject)',value:''},{key:'courseId',label:'شناسه دوره',value:''},{key:'description',label:'شرح صورتحساب',value:''},{key:'amount',label:'مبلغ',value:'',type:'number'},{key:'currency',label:'واحد پول (سه حرف بزرگ)',value:'USD'}],v=>{
      const amount=Number(v['amount']);if(!v['learnerSubject'].trim()||!v['courseId'].trim()||!v['description'].trim()||!Number.isFinite(amount)||amount<=0||! /^[A-Z]{3}$/.test(v['currency'])){this.dialogFailure('اطلاعات صورتحساب معتبر نیست؛ مبلغ مثبت و واحد پول سه حرف بزرگ باشد.');return;}
      this.http.post('/api/v1/admin/billing/invoices',{learnerSubject:v['learnerSubject'].trim(),courseId:v['courseId'].trim(),description:v['description'].trim(),amount,currency:v['currency']}).pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ایجاد صورتحساب ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.invoiceId.set((result as any)['id']??'');this.setOperation('صورتحساب با موفقیت ایجاد شد. شناسه آن در کادر عملیات قرار گرفت.',false);this.closeDialog();}});
    });
  }
  issueInvoice():void {const id=this.invoiceId().trim();if(!id){this.setOperation('ابتدا شناسه صورتحساب را وارد کنید.',true);return;}this.requestConfirmation('صورتحساب با شناسه «'+id+'» صادر شود؟',()=>{this.http.post('/api/v1/admin/billing/invoices/'+encodeURIComponent(id)+'/issue',{}).pipe(catchError(e=>{this.setOperation(e?.error?.message??'صدور صورتحساب ناموفق بود.',true);return of(null);})).subscribe(result=>{if(result)this.setOperation('صورتحساب صادر شد.',false);});});}
  voidInvoice():void {const id=this.invoiceId().trim();if(!id){this.setOperation('ابتدا شناسه صورتحساب را وارد کنید.',true);return;}this.requestConfirmation('صورتحساب با شناسه «'+id+'» باطل شود؟ این عملیات وضعیت صورتحساب را تغییر می‌دهد.',()=>{this.http.post('/api/v1/admin/billing/invoices/'+encodeURIComponent(id)+'/void',{}).pipe(catchError(e=>{this.setOperation(e?.error?.message??'ابطال صورتحساب ناموفق بود.',true);return of(null);})).subscribe(result=>{if(result)this.setOperation('صورتحساب با موفقیت باطل شد.',false);});});}
  private setOperation(message:string,isError:boolean):void {this.operationMessage.set(message);this.operationError.set(isError);}
  viewUser(row:Record<string,any>):void {this.loading.set(true);this.http.get<Record<string,any>>('/api/v1/admin/users/'+encodeURIComponent(row['id'])).pipe(catchError(e=>{this.error.set(e?.error?.message??'دریافت جزئیات هنرجو ناموفق بود.');return of(null);})).subscribe(result=>{this.loading.set(false);if(result)this.learnerDetail.set(result);});}
  private requestConfirmation(message:string,action:()=>void):void {this.confirmMessage.set(message);this.confirmAction=action;this.confirmOpen.set(true);}
  cancelConfirmation():void {this.confirmOpen.set(false);this.confirmAction=null;}
  acceptConfirmation():void {const action=this.confirmAction;this.cancelConfirmation();action?.();}
  private openDialog(title:string,fields:DialogField[],action:(values:Record<string,string>)=>void):void { this.error.set('');this.dialogTitle.set(title);this.dialogFields.set(fields);this.dialogAction=action;this.dialogOpen.set(true); }
  closeDialog():void {this.dialogOpen.set(false);this.dialogAction=null;this.dialogFields.set([]);this.savingDialog.set(false);}
  setDialogValue(key:string,value:string):void {this.dialogFields.update(fields=>fields.map(field=>field.key===key?{...field,value}:field));}
  submitDialog():void {if(this.savingDialog())return;const values=Object.fromEntries(this.dialogFields().map(field=>[field.key,field.value]));if(this.dialogFields().some(field=>(field.key==='title'||field.key==='slug'||field.key==='prompt')&&!field.value.trim())){this.dialogFailure('فیلدهای ضروری را تکمیل کنید.');return;}const action=this.dialogAction;if(!action)return;this.savingDialog.set(true);action(values);}
  private dialogFailure(message:string):void {this.error.set(message);this.savingDialog.set(false);}
  createAssessment():void {
    this.openDialog('ایجاد آزمون',[{key:'courseId',label:'شناسه دوره',value:''},{key:'title',label:'عنوان آزمون',value:''},{key:'description',label:'توضیحات',value:'',type:'textarea'},{key:'passingScorePercent',label:'درصد نمره قبولی',value:'60',type:'number'},{key:'maxAttempts',label:'حداکثر دفعات مجاز',value:'1',type:'number'}],v=>{
      const pass=Number(v['passingScorePercent']),attempts=Number(v['maxAttempts']);
      if(!v['courseId'].trim()||!Number.isInteger(pass)||pass<0||pass>100||!Number.isInteger(attempts)||attempts<0){this.dialogFailure('شناسه دوره و مقادیر معتبر را وارد کنید.');return;}
      this.http.post('/api/v1/admin/assessments/courses/'+encodeURIComponent(v['courseId'].trim()),{title:v['title'].trim(),description:v['description'],passingScorePercent:pass,maxAttempts:attempts}).pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ایجاد آزمون ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});
    });
  }
  editAssessment(row:Record<string,any>):void {
    this.openDialog('ویرایش آزمون',[{key:'title',label:'عنوان آزمون',value:row['title']??''},{key:'description',label:'توضیحات',value:row['description']??'',type:'textarea'},{key:'passingScorePercent',label:'درصد نمره قبولی',value:String(row['passingScorePercent']??60),type:'number'},{key:'maxAttempts',label:'حداکثر دفعات مجاز',value:String(row['maxAttempts']??1),type:'number'}],v=>{
      const pass=Number(v['passingScorePercent']),attempts=Number(v['maxAttempts']);if(!Number.isInteger(pass)||pass<0||pass>100||!Number.isInteger(attempts)||attempts<0){this.dialogFailure('مقادیر واردشده معتبر نیستند.');return;}
      this.http.put('/api/v1/admin/assessments/'+row['id'],{title:v['title'].trim(),description:v['description'],passingScorePercent:pass,maxAttempts:attempts}).pipe(catchError(e=>{this.dialogFailure(e?.error?.message??'ویرایش آزمون ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});
    });
  }
  publishAssessment(row:Record<string,any>):void {
    this.requestConfirmation('آزمون منتشر شود؟',()=>{
    this.http.post('/api/v1/admin/assessments/'+row['id']+'/publish',{}).pipe(catchError(e=>{this.error.set(e?.error?.message??'انتشار آزمون ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});});
  }
  archiveAssessment(row:Record<string,any>):void {
    this.requestConfirmation('آزمون «'+row['title']+'» بایگانی شود؟',()=>{
    this.http.delete('/api/v1/admin/assessments/'+row['id']).pipe(catchError(e=>{this.error.set(e?.error?.message??'بایگانی آزمون ناموفق بود.');return of(null);})).subscribe(()=>this.load());});
  }
  openQuestions(row:Record<string,any>):void {this.selectedAssessment.set(row);this.questionPage.set(0);this.loadQuestions();}
  closeQuestions():void {this.selectedAssessment.set(null);this.questions.set([]);this.error.set('');this.load();}
  loadQuestions():void {
    const assessment=this.selectedAssessment();if(!assessment)return;
    this.loading.set(true);this.error.set('');
    const params=new HttpParams().set('page',this.questionPage()).set('size',this.size());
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
    this.http.delete('/api/v1/admin/assessments/'+assessment['id']+'/questions/'+question['id']).pipe(catchError(e=>{this.error.set(e?.error?.message??'حذف سؤال ناموفق بود.');return of(null);})).subscribe(()=>this.loadQuestions());});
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
    this.http.delete('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id']).pipe(catchError(e=>{this.error.set('بایگانی درس ناموفق بود.');return of(null);})).subscribe(()=>this.loadLessons());});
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
  archiveCourse(row:Record<string,any>):void { this.requestConfirmation('دوره «'+row['title']+'» بایگانی شود؟',()=>{ this.http.delete(this.config().endpoint+'/'+row['id']).pipe(catchError(e=>{this.error.set('بایگانی دوره ناموفق بود.');return of(null);})).subscribe(()=>this.load());}); }
  toggleUser(row:Record<string,any>):void { const status=row['status']==='ACTIVE'?'SUSPENDED':'ACTIVE'; this.requestConfirmation(status==='SUSPENDED'?'این حساب تعلیق شود؟':'این حساب دوباره فعال شود؟',()=>{ this.http.patch(this.config().endpoint+'/'+row['id']+'/status',{status}).pipe(catchError(e=>{this.error.set('تغییر وضعیت کاربر ناموفق بود.');return of(null);})).subscribe(result=>{if(result){this.closeDialog();this.load();}});}); }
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
  statusLabel(value:string):string{return ({DRAFT:'پیش‌نویس',PUBLISHED:'منتشرشده',ARCHIVED:'بایگانی',ACTIVE:'فعال',SUSPENDED:'تعلیق‌شده'} as Record<string,string>)[value]??value??'—';}
  formatValue(value:any):string {if(!value)return '—';if(typeof value==='string' && /^\d{4}-\d\d-\d\dT/.test(value))return new Intl.DateTimeFormat('fa-IR',{dateStyle:'medium'}).format(new Date(value));return String(value);}
  private toLocal(date:Date):string {const offset=date.getTimezoneOffset();return new Date(date.getTime()-offset*60000).toISOString().slice(0,16);}
}
