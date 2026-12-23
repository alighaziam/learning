import { CommonModule } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { debounceTime, distinctUntilChanged, Subject, switchMap, catchError, of } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

type ResourceKey = 'courses' | 'learners' | 'lessons' | 'enrollments' | 'assessments' | 'billing' | 'analytics' | 'notifications';
interface Column { key: string; label: string; }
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
            <tbody>@for (row of rows(); track row['id']) { <tr>@for (column of config().columns; track column.key) { <td>@if(column.key === 'status'){<span class="status-pill" [class.success]="row[column.key] === 'PUBLISHED' || row[column.key] === 'ACTIVE'" [class.warning]="row[column.key] === 'DRAFT' || row[column.key] === 'SUSPENDED'">{{ statusLabel(row[column.key]) }}</span>} @else { {{ formatValue(row[column.key]) }} }</td> } @if(key==='courses'){<td><div class="row-actions"><button class="table-action" (click)="editCourse(row)">ویرایش</button>@if(row['status']==='DRAFT'){<button class="table-action positive" (click)="changeCourseStatus(row,'PUBLISHED')">انتشار</button>}@if(row['status']==='PUBLISHED'){<button class="table-action" (click)="changeCourseStatus(row,'DRAFT')">پیش‌نویس</button>}<button class="table-action danger" (click)="archiveCourse(row)">بایگانی</button></div></td>} @if(key==='learners'){<td><button class="table-action" (click)="toggleUser(row)">{{row['status']==='ACTIVE'?'تعلیق':'فعال‌سازی'}}</button></td>}</tr> }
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
  readonly courseId=signal(''); readonly lessonReady=signal(false);
  readonly searchInput=new Subject<string>();
  constructor(){
    this.searchInput.pipe(debounceTime(350),distinctUntilChanged(),takeUntilDestroyed(this.destroyRef)).subscribe(value=>{this.query.set(value);this.page.set(0);if(this.key==='lessons')this.loadLessons();else this.load();});
    if(this.config().endpoint && this.key!=='analytics') this.load();
    if(this.key==='analytics'){const now=new Date();const before=new Date(now.getTime()-7*86400000);this.to.set(this.toLocal(now));this.from.set(this.toLocal(before));}
  }
  loadLessons():void {
    const course=this.courseId().trim();if(!course){this.error.set('شناسه دوره را وارد کنید.');return;}
    this.lessonReady.set(true);this.loading.set(true);this.error.set('');
    let params=new HttpParams().set('page',this.page()).set('size',this.size());
    if(this.query().trim())params=params.set('q',this.query().trim());
    if(this.status())params=params.set('status',this.status());
    this.http.get<any>('/api/v1/admin/courses/'+encodeURIComponent(course)+'/lessons',{params}).pipe(takeUntilDestroyed(this.destroyRef),catchError(e=>{this.error.set(e?.status===404?'دوره پیدا نشد یا شناسه آن معتبر نیست.':e?.status===403?'دسترسی مدیریتی مجاز نیست.':'دریافت درس‌ها ناموفق بود.');return of(null);})).subscribe(result=>{
      this.loading.set(false);if(!result)return;this.rows.set(result.content??[]);this.total.set(result.totalElements??0);this.pages.set(Math.max(1,result.totalPages??1));
    });
  }
  createLesson():void {
    const title=window.prompt('عنوان درس را وارد کنید');if(!title?.trim())return;
    const slug=window.prompt('شناسه لاتین درس را وارد کنید');if(!slug?.trim())return;
    const summary=window.prompt('خلاصه درس (اختیاری)')??'';
    const body=window.prompt('متن درس (اختیاری)')??'';
    const order=Number(window.prompt('ترتیب درس','1')??'1');if(!Number.isInteger(order)||order<1){this.error.set('ترتیب درس باید عدد صحیح مثبت باشد.');return;}
    this.http.post('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons',{title:title.trim(),slug:slug.trim(),summary,body,order}).pipe(catchError(e=>{this.error.set(e?.status===409?'شناسه درس تکراری است.':'ایجاد درس ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.loadLessons();});
  }
  editLesson(row:Record<string,any>):void {
    const title=window.prompt('عنوان درس',row['title']??'');if(!title?.trim())return;
    const slug=window.prompt('شناسه لاتین',row['slug']??'');if(!slug?.trim())return;
    const summary=window.prompt('خلاصه درس',row['summary']??'')??'';
    const body=window.prompt('متن درس',row['body']??'')??'';
    const order=Number(window.prompt('ترتیب درس',String(row['order']??1))??'1');if(!Number.isInteger(order)||order<1){this.error.set('ترتیب درس باید عدد صحیح مثبت باشد.');return;}
    this.http.put('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id'],{title:title.trim(),slug:slug.trim(),summary,body,order}).pipe(catchError(e=>{this.error.set('ویرایش درس ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.loadLessons();});
  }
  changeLessonStatus(row:Record<string,any>,status:string):void {
    if(!window.confirm('وضعیت درس تغییر کند؟'))return;
    const params=new HttpParams().set('status',status);
    this.http.patch('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id']+'/status',null,{params}).pipe(catchError(e=>{this.error.set('تغییر وضعیت درس ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.loadLessons();});
  }
  archiveLesson(row:Record<string,any>):void {
    if(!window.confirm('درس «'+row['title']+'» بایگانی شود؟'))return;
    this.http.delete('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/lessons/'+row['id']).pipe(catchError(e=>{this.error.set('بایگانی درس ناموفق بود.');return of(null);})).subscribe(()=>this.loadLessons());
  }
  createCourse():void { const title=window.prompt('عنوان دوره را وارد کنید'); if(!title?.trim())return; const slug=window.prompt('شناسه لاتین را وارد کنید'); if(!slug?.trim())return; const summary=window.prompt('توضیحات دوره (اختیاری)')??''; this.http.post(this.config().endpoint!,{title:title.trim(),slug:slug.trim(),summary}).pipe(catchError(e=>{this.error.set(e?.status===409?'این شناسه قبلاً ثبت شده است.':'ایجاد دوره ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.load();}); }
  editCourse(row:Record<string,any>):void { const title=window.prompt('عنوان دوره',row['title']??''); if(!title?.trim())return; const slug=window.prompt('شناسه لاتین',row['slug']??''); if(!slug?.trim())return; const summary=window.prompt('توضیحات دوره',row['summary']??'')??''; this.http.put(this.config().endpoint+'/'+row['id'],{title:title.trim(),slug:slug.trim(),summary}).pipe(catchError(e=>{this.error.set('ویرایش دوره ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.load();}); }
  changeCourseStatus(row:Record<string,any>,status:string):void { if(!window.confirm('وضعیت دوره تغییر کند؟'))return; this.http.patch(this.config().endpoint+'/'+row['id']+'/status',{status}).pipe(catchError(e=>{this.error.set('تغییر وضعیت دوره ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.load();}); }
  archiveCourse(row:Record<string,any>):void { if(!window.confirm('دوره «'+row['title']+'» بایگانی شود؟'))return; this.http.delete(this.config().endpoint+'/'+row['id']).pipe(catchError(e=>{this.error.set('بایگانی دوره ناموفق بود.');return of(null);})).subscribe(()=>this.load()); }
  toggleUser(row:Record<string,any>):void { const status=row['status']==='ACTIVE'?'SUSPENDED':'ACTIVE'; if(!window.confirm(status==='SUSPENDED'?'این حساب تعلیق شود؟':'این حساب دوباره فعال شود؟'))return; this.http.patch(this.config().endpoint+'/'+row['id']+'/status',{status}).pipe(catchError(e=>{this.error.set('تغییر وضعیت کاربر ناموفق بود.');return of(null);})).subscribe(result=>{if(result)this.load();}); }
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
