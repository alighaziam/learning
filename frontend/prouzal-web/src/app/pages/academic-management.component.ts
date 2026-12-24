import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface AcademicYear { id:string; title:string; startsOn:string; endsOn:string; status:'PLANNED'|'ACTIVE'|'CLOSED'; }
interface Classroom { id:string; academicYearId:string; title:string; gradeCode:string; capacity:number; teacherCount:number; learnerCount:number; }
interface Member { id:string; classroomId:string; userSubject:string; role:'TEACHER'|'LEARNER'; }
interface DirectoryUser { id:string; externalSubject:string; email:string; displayName:string; status:string; }
interface CourseOption { id:string; title:string; slug:string; status:string; }
interface ClassCourse { courseId:string; title:string; slug:string; status:string; }

@Component({
  selector:'pz-academic-management', standalone:true,
  template:`
    <div class="page-heading"><div><h1>سال تحصیلی و کلاس‌ها</h1><p>تعریف دوره‌های تحصیلی، مدیریت کلاس‌ها و فهرست اعضا</p></div></div>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    @if(message()){<p class="notice success" role="status">{{message()}}</p>}
    @if(loading()){<p role="status">در حال دریافت اطلاعات...</p>}
    <section class="panel">
      <h2>تعریف سال تحصیلی</h2>
      <form class="form-grid" (submit)="createYear(title.value, starts.value, ends.value); $event.preventDefault()">
        <label>عنوان سال تحصیلی<input #title required maxlength="120" placeholder="۱۴۰۵–۱۴۰۶"></label>
        <label>تاریخ شروع<input #starts type="date" required></label>
        <label>تاریخ پایان<input #ends type="date" required></label>
        <button class="btn btn-primary" [disabled]="loading()">ثبت سال تحصیلی</button>
      </form>
    </section>
    <section class="panel">
      <div class="section-head"><h2>سال‌های تحصیلی</h2><button class="btn btn-quiet" [disabled]="loading()" (click)="loadYears()">بروزرسانی</button></div>
      @for(year of years();track year.id){
        <article class="year-card" [class.chosen]="selectedYear()?.id===year.id">
          <div class="year-info"><strong>{{year.title}}</strong><span>{{year.startsOn}} تا {{year.endsOn}}</span><span class="status">{{statusLabel(year.status)}}</span></div>
          <div class="actions">
            <button class="btn btn-quiet" [disabled]="loading()" (click)="selectYear(year)">مدیریت کلاس‌ها</button>
            @if(year.status!=='ACTIVE'){<button class="btn btn-quiet" [disabled]="loading()" (click)="changeStatus(year,'ACTIVE')">فعال‌سازی</button>}
            @if(year.status!=='CLOSED'){<button class="btn btn-quiet" [disabled]="loading()" (click)="changeStatus(year,'CLOSED')">بستن سال</button>}
            @if(year.status!=='PLANNED'){<button class="btn btn-quiet" [disabled]="loading()" (click)="changeStatus(year,'PLANNED')">بازگردانی به برنامه‌ریزی</button>}
          </div>
        </article>
      } @empty { @if(!loading()){<p>هنوز سال تحصیلی تعریف نشده است.</p>} }
    </section>
    @if(selectedYear();as year){
      <section class="panel">
        <h2>کلاس‌های {{year.title}}</h2>
        <form class="form-grid" (submit)="createClass(classTitle.value, grade.value, +capacity.value); $event.preventDefault()">
          <label>نام کلاس<input #classTitle required maxlength="120" placeholder="کلاس پنجم الف"></label>
          <label>پایه تحصیلی<input #grade required maxlength="40" placeholder="پایه پنجم"></label>
          <label>ظرفیت<input #capacity type="number" min="1" max="1000" value="30" required></label>
          <button class="btn btn-primary" [disabled]="loading()">ایجاد کلاس</button>
        </form>
        @for(room of classrooms();track room.id){
          <article class="class-card">
            <div class="class-head"><div><h3>{{room.title}}</h3><span>{{room.gradeCode}} · ظرفیت {{room.capacity}} نفر · {{room.learnerCount}} دانش‌آموز · {{room.teacherCount}} معلم</span></div>
              <button class="btn btn-quiet" [disabled]="loading()" (click)="selectClass(room)">اعضای کلاس</button>
            </div>
            @if(selectedClass()?.id===room.id){
              <div class="roster">
                <h4>درس‌های اختصاص‌یافته به کلاس</h4>
                <p role="note">عضویت در کلاس و اختصاص درس، ثبت‌نام دانش‌آموز در دوره را ایجاد نمی‌کند. برای دسترسی به درس و تکالیف، دانش‌آموز باید جداگانه در دوره ثبت‌نام شود.</p>
                <form class="form-grid" (submit)="searchCourses(courseQuery.value); $event.preventDefault()">
                  <label>جست‌وجوی درس منتشرشده<input #courseQuery maxlength="180" placeholder="نام درس"></label>
                  <button class="btn btn-quiet" [disabled]="loading()">جست‌وجوی درس</button>
                </form>
                @for(course of courseResults();track course.id){
                  <div class="member-row"><span>{{course.title}} · {{course.slug}}</span><button class="btn btn-quiet" [disabled]="loading()" (click)="assignCourse(room,course)">اختصاص به کلاس</button></div>
                }
                <h4>درس‌های این کلاس</h4>
                @for(course of assignedCourses();track course.courseId){
                  <div class="member-row"><span>{{course.title}} · {{course.slug}}</span><button class="btn btn-quiet" [disabled]="loading()" (click)="removeCourse(room,course)">حذف درس از کلاس</button></div>
                } @empty {<p>هنوز درسی به این کلاس اختصاص داده نشده است.</p>}
                <h4>افزودن عضو</h4>
                <form class="form-grid" (submit)="searchUsers(userQuery.value); $event.preventDefault()">
                  <label>جست‌وجوی کاربر (نام یا ایمیل)<input #userQuery maxlength="160" placeholder="نام یا ایمیل کاربر"></label>
                  <button class="btn btn-quiet" [disabled]="loading()">جست‌وجو</button>
                </form>
                @for(user of userResults();track user.id){
                  <div class="member-row"><span>{{user.displayName}} · {{user.email}} · {{user.status}}</span><button type="button" class="btn btn-quiet" [disabled]="user.status!=='ACTIVE'" (click)="chooseUser(user)">انتخاب کاربر</button></div>
                }
                <form class="form-grid" (submit)="addMember(room, subject.value, role.value); $event.preventDefault()">
                  <label>شناسه کاربر در سامانه هویت<input #subject required maxlength="255" [value]="selectedSubject()" (input)="selectedSubject.set(subject.value)" placeholder="شناسه subject کاربر"></label>
                  <label>نقش<select #role><option value="LEARNER">دانش‌آموز</option><option value="TEACHER">معلم</option></select></label>
                  <button class="btn btn-primary" [disabled]="loading()">افزودن</button>
                </form>
                <h4>فهرست اعضا</h4>
                @for(member of members();track member.id){
                  <div class="member-row"><span>{{member.userSubject}}</span><span>{{member.role==='TEACHER'?'معلم':'دانش‌آموز'}}</span><button class="btn btn-quiet" [disabled]="loading()" (click)="removeMember(room,member)">حذف از کلاس</button></div>
                } @empty {<p>عضوی برای این کلاس ثبت نشده است.</p>}
              </div>
            }
          </article>
        } @empty {<p>برای این سال تحصیلی کلاسی تعریف نشده است.</p>}
      </section>
    }
  `,
  styles:[`
    .panel{margin-bottom:1rem}.form-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(180px,1fr));gap:.9rem;align-items:end}
    label{display:grid;gap:.4rem}input,select{width:100%;padding:.65rem;border:1px solid #cbd5e1;border-radius:9px;background:var(--surface,#fff);color:inherit}
    .section-head,.class-head,.year-card,.member-row{display:flex;align-items:center;justify-content:space-between;gap:.8rem;flex-wrap:wrap}
    .year-card,.class-card{border:1px solid var(--border,#dbe4ec);border-radius:12px;padding:1rem;margin:.8rem 0}.year-card.chosen{border-color:var(--primary,#2563eb)}
    .year-info{display:flex;align-items:center;gap:1rem;flex-wrap:wrap}.year-info span,.class-head span{color:var(--muted,#64748b);font-size:.9rem}.status{border-radius:99px;background:var(--surface-muted,#f1f5f9);padding:.25rem .7rem}
    .actions{display:flex;gap:.4rem;flex-wrap:wrap}.roster{border-top:1px solid var(--border,#dbe4ec);margin-top:1rem;padding-top:1rem}
    .member-row{padding:.65rem 0;border-bottom:1px solid var(--border,#e2e8f0)}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}
    @media(max-width:600px){.year-info{align-items:flex-start;flex-direction:column;gap:.3rem}.actions{width:100%}}
  `]
})
export class AcademicManagementComponent {
  private readonly http=inject(HttpClient);
  readonly years=signal<AcademicYear[]>([]);
  readonly classrooms=signal<Classroom[]>([]);
  readonly members=signal<Member[]>([]);
  readonly userResults=signal<DirectoryUser[]>([]);
  readonly courseResults=signal<CourseOption[]>([]);
  readonly assignedCourses=signal<ClassCourse[]>([]);
  readonly selectedSubject=signal('');
  readonly selectedYear=signal<AcademicYear|null>(null);
  readonly selectedClass=signal<Classroom|null>(null);
  readonly loading=signal(false);
  readonly error=signal('');
  readonly message=signal('');
  constructor(){void this.loadYears();}
  async loadYears():Promise<void>{this.loading.set(true);this.error.set('');try{this.years.set(await firstValueFrom(this.http.get<AcademicYear[]>('/api/v1/admin/academic-years')));}catch{this.error.set('دریافت سال‌های تحصیلی ناموفق بود.');}finally{this.loading.set(false);}}
  async createYear(title:string,startsOn:string,endsOn:string):Promise<void>{if(!title.trim()||!startsOn||!endsOn||endsOn<=startsOn){this.error.set('عنوان و بازه معتبر سال تحصیلی را وارد کنید.');return;}this.loading.set(true);this.error.set('');this.message.set('');try{await firstValueFrom(this.http.post('/api/v1/admin/academic-years',{title:title.trim(),startsOn,endsOn}));await this.loadYears();this.message.set('سال تحصیلی ایجاد شد.');}catch{this.error.set('ایجاد سال تحصیلی ناموفق بود؛ عنوان تکراری یا بازه نامعتبر را بررسی کنید.');}finally{this.loading.set(false);}}
  async changeStatus(year:AcademicYear,status:AcademicYear['status']):Promise<void>{this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.patch('/api/v1/admin/academic-years/'+encodeURIComponent(year.id)+'/status',{status}));await this.loadYears();if(this.selectedYear()?.id===year.id)this.selectedYear.set({...year,status});this.message.set('وضعیت سال تحصیلی تغییر کرد.');}catch{this.error.set('تغییر وضعیت سال تحصیلی ناموفق بود.');}finally{this.loading.set(false);}}
  async selectYear(year:AcademicYear):Promise<void>{this.selectedYear.set(year);this.selectedClass.set(null);this.members.set([]);this.loading.set(true);this.error.set('');try{this.classrooms.set(await firstValueFrom(this.http.get<Classroom[]>('/api/v1/admin/academic-years/'+encodeURIComponent(year.id)+'/classes')));}catch{this.error.set('دریافت کلاس‌ها ناموفق بود.');}finally{this.loading.set(false);}}
  async createClass(title:string,gradeCode:string,capacity:number):Promise<void>{const year=this.selectedYear();if(!year||!title.trim()||!gradeCode.trim()||!Number.isInteger(capacity)||capacity<1||capacity>1000){this.error.set('اطلاعات کلاس و ظرفیت بین ۱ تا ۱۰۰۰ را بررسی کنید.');return;}this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.post('/api/v1/admin/academic-years/'+encodeURIComponent(year.id)+'/classes',{title:title.trim(),gradeCode:gradeCode.trim(),capacity}));this.classrooms.set(await firstValueFrom(this.http.get<Classroom[]>('/api/v1/admin/academic-years/'+encodeURIComponent(year.id)+'/classes')));this.message.set('کلاس ایجاد شد.');}catch{this.error.set('ایجاد کلاس ناموفق بود؛ نام کلاس در این سال نباید تکراری باشد.');}finally{this.loading.set(false);}}
  async selectClass(room:Classroom):Promise<void>{this.selectedClass.set(room);this.loading.set(true);this.error.set('');try{const [members,courses]=await Promise.all([firstValueFrom(this.http.get<Member[]>('/api/v1/admin/classes/'+encodeURIComponent(room.id)+'/members')),firstValueFrom(this.http.get<ClassCourse[]>('/api/v1/admin/classes/'+encodeURIComponent(room.id)+'/courses'))]);this.members.set(members);this.assignedCourses.set(courses);}catch{this.error.set('دریافت اعضای کلاس ناموفق بود.');}finally{this.loading.set(false);}}
  async searchCourses(query:string):Promise<void>{this.loading.set(true);this.error.set('');try{const result=await firstValueFrom(this.http.get<{content:CourseOption[]}>('/api/v1/admin/catalog/courses',{params:{q:query.trim(),status:'PUBLISHED',page:0,size:20,sort:'title',direction:'ASC'}}));this.courseResults.set(result.content);}catch{this.error.set('جست‌وجوی درس‌ها ناموفق بود.');}finally{this.loading.set(false);}}
  async assignCourse(room:Classroom,course:CourseOption):Promise<void>{this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.post('/api/v1/admin/classes/'+encodeURIComponent(room.id)+'/courses',{courseId:course.id}));await this.selectClass(room);this.message.set('درس به کلاس اختصاص یافت.');}catch{this.error.set('اختصاص درس ناموفق بود؛ ممکن است درس قبلاً به کلاس اضافه شده باشد.');}finally{this.loading.set(false);}}
  async removeCourse(room:Classroom,course:ClassCourse):Promise<void>{if(!window.confirm('این درس از کلاس حذف شود؟'))return;this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.delete('/api/v1/admin/classes/'+encodeURIComponent(room.id)+'/courses/'+encodeURIComponent(course.courseId)));await this.selectClass(room);this.message.set('درس از کلاس حذف شد.');}catch{this.error.set('حذف درس از کلاس ناموفق بود.');}finally{this.loading.set(false);}}
  async searchUsers(query:string):Promise<void>{this.loading.set(true);this.error.set('');try{const result=await firstValueFrom(this.http.get<{items:DirectoryUser[]}>('/api/v1/admin/users',{params:{q:query.trim(),page:0,size:20}}));this.userResults.set(result.items);}catch{this.error.set('جست‌وجوی کاربران ناموفق بود.');}finally{this.loading.set(false);}}
  chooseUser(user:DirectoryUser):void{if(user.status!=='ACTIVE')return;this.selectedSubject.set(user.externalSubject);this.message.set('کاربر انتخاب شد؛ نقش را مشخص و افزودن را ثبت کنید.');}
  async addMember(room:Classroom,userSubject:string,role:string):Promise<void>{if(!userSubject.trim()||!['TEACHER','LEARNER'].includes(role)){this.error.set('شناسه کاربر و نقش معتبر را وارد کنید.');return;}this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.post('/api/v1/admin/classes/'+encodeURIComponent(room.id)+'/members',{userSubject:userSubject.trim(),role}));await this.selectClass(room);this.message.set('عضو به کلاس اضافه شد.');await this.refreshCounts();}catch{this.error.set('افزودن عضو ناموفق بود؛ ظرفیت کلاس و تکراری نبودن عضویت را بررسی کنید.');}finally{this.loading.set(false);}}
  async removeMember(room:Classroom,member:Member):Promise<void>{if(!window.confirm('این عضو از کلاس حذف شود؟'))return;this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.delete('/api/v1/admin/classes/'+encodeURIComponent(room.id)+'/members/'+encodeURIComponent(member.id)));await this.selectClass(room);this.message.set('عضو از کلاس حذف شد.');await this.refreshCounts();}catch{this.error.set('حذف عضو ناموفق بود.');}finally{this.loading.set(false);}}
  private async refreshCounts():Promise<void>{const year=this.selectedYear();if(year)this.classrooms.set(await firstValueFrom(this.http.get<Classroom[]>('/api/v1/admin/academic-years/'+encodeURIComponent(year.id)+'/classes')));}
  statusLabel(status:AcademicYear['status']):string{return status==='ACTIVE'?'فعال':status==='CLOSED'?'بسته':'برنامه‌ریزی‌شده';}
}
