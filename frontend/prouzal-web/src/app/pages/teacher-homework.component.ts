import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface Classroom { id:string; title:string; gradeCode:string; learnerCount:number; }
interface ClassCourse { courseId:string; title:string; slug:string; status:string; }
interface Homework { id:string; courseId:string; title:string; description:string; dueAt:string|null; createdAt:string; }
interface Submission { id:string; learnerSubject:string; answer:string; submittedAt:string; score:number|null; maxScore:number|null; feedback:string|null; reviewedAt:string|null; reviewedBy:string|null; }
interface PageResult<T> { items:T[]; page:number; size:number; totalElements:number; }
interface AttachmentMetadata { id:string; homeworkId:string; learnerSubject:string; fileName:string; contentType:string; fileSize:number; uploadedAt:string; }

@Component({
  selector:'pz-teacher-homework',standalone:true,imports:[DatePipe],
  template:`
    <div class="page-heading"><div><h1>کلاس‌ها و تکالیف من</h1><p>مشاهده تکالیف کلاس‌های تحت مسئولیت و بررسی پاسخ دانش‌آموزان</p></div><button class="btn btn-quiet" [disabled]="loading()" (click)="loadClasses()">بروزرسانی</button></div>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    @if(message()){<p class="notice success" role="status">{{message()}}</p>}
    @if(loading()){<p role="status">در حال دریافت اطلاعات...</p>}
    <section class="panel">
      <h2>کلاس‌های من</h2>
      @for(room of classrooms();track room.id){
        <button class="choice" [class.selected]="selectedClass()?.id===room.id" [disabled]="loading()" (click)="selectClass(room)">
          <strong>{{room.title}}</strong><span>{{room.gradeCode}} · {{room.learnerCount}} دانش‌آموز</span>
        </button>
      } @empty { @if(!loading()){<p>کلاسی برای حساب معلم ثبت نشده است.</p>} }
    </section>
    @if(selectedClass();as room){
      <section class="panel">
        <h2>درس‌های {{room.title}}</h2>
        @for(course of courses();track course.courseId){
          <button class="choice" [class.selected]="selectedCourse()?.courseId===course.courseId" [disabled]="loading()" (click)="selectCourse(course)">
            <strong>{{course.title}}</strong><span>{{course.slug}}</span>
          </button>
        } @empty { @if(!loading()){<p>درسی به این کلاس اختصاص داده نشده است.</p>} }
      </section>
    }
    @if(selectedCourse();as course){
      <section class="panel">
        <h2>تکالیف درس {{course.title}}</h2>
        <form class="create-form" (submit)="createHomework();$event.preventDefault()">
          <h3>تعریف تکلیف جدید</h3>
          <label>عنوان تکلیف<input [value]="newTitle()" maxlength="180" required (input)="newTitle.set($any($event.target).value)"></label>
          <label>شرح تکلیف<textarea [value]="newDescription()" maxlength="2000" required (input)="newDescription.set($any($event.target).value)"></textarea></label>
          <label>مهلت تحویل (اختیاری)<input type="datetime-local" [value]="newDueAt()" (input)="newDueAt.set($any($event.target).value)"></label>
          <button class="btn btn-primary" [disabled]="loading()">ایجاد تکلیف</button>
        </form>
        <form class="create-form" (submit)="createMission();$event.preventDefault()"><h3>{{editingMissionId() ? 'ویرایش مأموریت' : 'مأموریت امتیازی برای همین کلاس'}}</h3><label>عنوان<input [value]="missionTitle()" maxlength="180" required (input)="missionTitle.set($any($event.target).value)"></label><label>شرح<textarea [value]="missionDescription()" maxlength="1900" required (input)="missionDescription.set($any($event.target).value)"></textarea></label><label>دانش‌آموز<select [value]="missionTarget()" (change)="missionTarget.set($any($event.target).value)"><option value="">همه دانش‌آموزان کلاس</option>@for(learner of missionLearners();track learner){<option [value]="learner">{{learner}}</option>}</select></label><label>امتیاز پس از بررسی<input type="number" min="1" max="1000" required [value]="missionPoints()" (input)="missionPoints.set(+$any($event.target).value)"></label><label>حداقل نمره برای امتیاز (درصد)<input type="number" min="0" max="100" required [value]="missionMinPercent()" (input)="missionMinPercent.set(+$any($event.target).value)"></label><label>مهلت تحویل (اختیاری)<input type="datetime-local" [value]="missionDueAt()" (input)="missionDueAt.set($any($event.target).value)"></label><label><input type="checkbox" [checked]="missionCloseAtDue()" (change)="missionCloseAtDue.set($any($event.target).checked)"> بستن تحویل پس از مهلت</label><p>امتیاز پس از ارزیابی و رسیدن به حداقل نمره محاسبه می‌شود. ویرایش و حذف تا پیش از اولین پاسخ یا پیوست امکان دارد.</p><button class="btn btn-primary" [disabled]="loading()">{{editingMissionId() ? 'ذخیره تغییرات' : 'ایجاد مأموریت'}}</button>@if(editingMissionId()){<button type="button" class="btn btn-quiet" (click)="resetMission()">انصراف</button>}</form>
        <label>تعداد در صفحه <select [value]="homeworkSize()" [disabled]="loading()" (change)="changeHomeworkSize(+$any($event.target).value)">@for(size of pageSizes;track size){<option [value]="size">{{size}}</option>}</select></label>
        <p>تعداد کل: {{homeworkTotal()}}</p>
        @for(item of homework();track item.id;let index=$index){
          <button class="choice" [class.selected]="selectedHomework()?.id===item.id" [disabled]="loading()" (click)="selectHomework(item)">
            <strong>{{homeworkPage()*homeworkSize()+index+1}}. {{item.title}}</strong><span>{{item.dueAt ? ('مهلت: '+(item.dueAt | date:'yyyy/MM/dd HH:mm')) : 'بدون مهلت'}}</span>
          </button>
        } @empty { @if(!loading()){<p>برای این درس تکلیفی ثبت نشده است.</p>} }
        <div class="pagination"><button class="btn btn-quiet" [disabled]="loading() || homeworkPage()===0" (click)="loadHomework(homeworkPage()-1)">صفحه قبل</button><span>صفحه {{homeworkPage()+1}} از {{pageCount(homeworkTotal(),homeworkSize())}}</span><button class="btn btn-quiet" [disabled]="loading() || (homeworkPage()+1)*homeworkSize()>=homeworkTotal()" (click)="loadHomework(homeworkPage()+1)">صفحه بعد</button></div>
      </section>
    }
    @if(selectedHomework();as item){
      <section class="panel">
        <h2>پاسخ‌های «{{item.title}}»</h2>
        @if(selectedMission()){<button type="button" class="btn btn-quiet" [disabled]="loading()" (click)="editMission(item)">ویرایش مأموریت</button> <button type="button" class="btn btn-quiet" [disabled]="loading()" (click)="deleteMission(item)">حذف مأموریت</button>}
        <label>تعداد در صفحه <select [value]="submissionSize()" [disabled]="loading()" (change)="changeSubmissionSize(+$any($event.target).value)">@for(size of pageSizes;track size){<option [value]="size">{{size}}</option>}</select></label>
        <p>تعداد کل: {{submissionTotal()}}</p>
        @for(sub of submissions();track sub.id;let index=$index){
          <article class="submission">
            <div class="sub-head"><strong>{{submissionPage()*submissionSize()+index+1}}. {{sub.learnerSubject}}</strong><span>{{sub.submittedAt | date:'yyyy/MM/dd HH:mm'}}</span></div>
            <p class="answer">{{sub.answer}}</p>@if(attachments()[sub.learnerSubject];as attachment){<p class="reviewed">فایل پیوست: {{attachment.fileName}} · {{formatSize(attachment.fileSize)}} <button type="button" class="btn btn-quiet" [disabled]="loading()" (click)="downloadAttachment(item,sub)">دریافت فایل</button></p>}
            @if(sub.reviewedAt){<p class="reviewed">نمره قبلی: {{sub.score}} از {{sub.maxScore}} · {{sub.feedback || 'بدون بازخورد'}}</p>}
            @if(sub.reviewedAt){<p>پس از بررسی محتوا و داشتن اجازه انتشار، می‌توانید متن پاسخ و ویدئوی WebM پیوست‌شده را برای همین کلاس منتشر کنید.</p><label><input type="checkbox" [checked]="publicationPermissions()[sub.id] || false" (change)="setPublicationPermission(sub.id,$any($event.target).checked)"> اجازه انتشار این محتوا، تصویر و صدا را بررسی کرده‌ام.</label><button type="button" class="btn btn-quiet" [disabled]="loading() || !publicationPermissions()[sub.id]" (click)="publish(sub)">انتشار برای کلاس</button> <button type="button" class="btn btn-quiet" [disabled]="loading()" (click)="unpublish(sub)">توقف انتشار</button>}
            <form class="review-form" (submit)="review(item,sub,+score.value,+maxScore.value,feedback.value);$event.preventDefault()">
              <label>نمره<input #score type="number" min="0" step="0.01" [value]="sub.score ?? ''" required></label>
              <label>از<input #maxScore type="number" min="0.01" step="0.01" [value]="sub.maxScore ?? 20" required></label>
              <label class="feedback">بازخورد<textarea #feedback maxlength="2000" [value]="sub.feedback ?? ''"></textarea></label>
              <button class="btn btn-primary" [disabled]="loading()">ثبت ارزیابی</button>
            </form>
          </article>
        } @empty { @if(!loading()){<p>هنوز پاسخی برای این تکلیف ثبت نشده است.</p>} }
        <div class="pagination"><button class="btn btn-quiet" [disabled]="loading() || submissionPage()===0" (click)="loadSubmissions(submissionPage()-1)">صفحه قبل</button><span>صفحه {{submissionPage()+1}} از {{pageCount(submissionTotal(),submissionSize())}}</span><button class="btn btn-quiet" [disabled]="loading() || (submissionPage()+1)*submissionSize()>=submissionTotal()" (click)="loadSubmissions(submissionPage()+1)">صفحه بعد</button></div>
      </section>
    }
  `,
  styles:[`
    .panel{margin-bottom:1rem}.choice{width:100%;display:flex;justify-content:space-between;align-items:center;gap:1rem;padding:.85rem 1rem;margin:.5rem 0;border:1px solid var(--border,#dbe4ec);border-radius:10px;background:var(--surface,#fff);color:inherit;text-align:right;cursor:pointer}
    .choice span,.sub-head span{color:var(--muted,#64748b);font-size:.9rem}.choice.selected{border-color:var(--primary,#2563eb);background:var(--surface-muted,#f8fafc)}
    .submission{border:1px solid var(--border,#dbe4ec);border-radius:12px;padding:1rem;margin:.8rem 0}.sub-head{display:flex;justify-content:space-between;gap:1rem;flex-wrap:wrap}
    .answer{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.8;padding:.8rem;background:var(--surface-muted,#f8fafc);border-radius:8px}.reviewed{color:var(--muted,#64748b)}
    .review-form{display:grid;grid-template-columns:repeat(2,minmax(120px,1fr));gap:.8rem;align-items:end}.review-form label{display:grid;gap:.4rem}.review-form input,.review-form textarea{width:100%;padding:.65rem;border:1px solid #cbd5e1;border-radius:8px;background:var(--surface,#fff);color:inherit}.feedback{grid-column:1/-1}.review-form textarea{min-height:75px}
    .notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}.create-form{display:grid;grid-template-columns:repeat(2,minmax(180px,1fr));gap:.75rem;padding:1rem;margin:1rem 0;border:1px solid var(--border,#dbe4ec);border-radius:12px}.create-form h3,.create-form label:nth-of-type(2){grid-column:1/-1}.create-form label{display:grid;gap:.4rem}.create-form input,.create-form textarea{width:100%;padding:.65rem;border:1px solid #cbd5e1;border-radius:8px;background:var(--surface,#fff);color:inherit}.create-form textarea{min-height:75px}.create-form button{justify-self:start}.pagination{display:flex;align-items:center;gap:.75rem;flex-wrap:wrap;margin-top:1rem}
    @media(max-width:600px){.create-form{grid-template-columns:1fr}.create-form h3,.create-form label:nth-of-type(2){grid-column:auto}.review-form{grid-template-columns:1fr}.feedback{grid-column:auto}.choice{align-items:flex-start;flex-direction:column}}
  `]
})
export class TeacherHomeworkComponent {
  private readonly http=inject(HttpClient);
  readonly classrooms=signal<Classroom[]>([]);
  readonly courses=signal<ClassCourse[]>([]);
  readonly homework=signal<Homework[]>([]);
  readonly submissions=signal<Submission[]>([]);
  readonly attachments=signal<Record<string,AttachmentMetadata>>({});
  readonly publicationPermissions=signal<Record<string,boolean>>({});
  setPublicationPermission(id:string,value:boolean):void{this.publicationPermissions.update(current=>({...current,[id]:value}));}
  readonly pageSizes=[5,10,15,20,100];
  readonly homeworkPage=signal(0); readonly homeworkSize=signal(20); readonly homeworkTotal=signal(0);
  readonly submissionPage=signal(0); readonly submissionSize=signal(20); readonly submissionTotal=signal(0);
  readonly selectedClass=signal<Classroom|null>(null);
  readonly selectedCourse=signal<ClassCourse|null>(null);
  readonly selectedHomework=signal<Homework|null>(null);
  readonly loading=signal(false);
  readonly error=signal('');
  readonly message=signal('');
  readonly newTitle=signal('');
  readonly newDescription=signal('');
  readonly newDueAt=signal('');
  readonly missionTitle=signal(''); readonly missionDescription=signal(''); readonly missionDueAt=signal(''); readonly missionPoints=signal(20);
  readonly missionTarget=signal(''); readonly missionMinPercent=signal(0); readonly missionCloseAtDue=signal(false); readonly missionLearners=signal<string[]>([]); readonly editingMissionId=signal(''); readonly selectedMission=signal(false);
  constructor(){void this.loadClasses();}
  async loadClasses():Promise<void>{this.loading.set(true);this.error.set('');try{this.classrooms.set(await firstValueFrom(this.http.get<Classroom[]>('/api/v1/teacher/classes')));}catch{this.error.set('دریافت کلاس‌های شما ناموفق بود. دسترسی نقش معلم را بررسی کنید.');}finally{this.loading.set(false);}}
  async selectClass(room:Classroom):Promise<void>{this.selectedClass.set(room);this.selectedCourse.set(null);this.selectedHomework.set(null);this.courses.set([]);this.homework.set([]);this.submissions.set([]);this.missionLearners.set([]);this.resetMission();this.loading.set(true);this.error.set('');try{const [courses,learners]=await Promise.all([firstValueFrom(this.http.get<ClassCourse[]>('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/courses')),firstValueFrom(this.http.get<string[]>('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/mission-learners'))]);this.courses.set(courses);this.missionLearners.set(learners);}catch{this.error.set('دریافت درس‌ها یا دانش‌آموزان کلاس ناموفق بود.');}finally{this.loading.set(false);}}
  pageCount(total:number,size:number):number{return Math.max(1,Math.ceil(total/size));}
  async changeHomeworkSize(size:number):Promise<void>{this.homeworkSize.set(size);await this.loadHomework(0);}
  async changeSubmissionSize(size:number):Promise<void>{this.submissionSize.set(size);await this.loadSubmissions(0);}
  async selectCourse(course:ClassCourse):Promise<void>{this.selectedCourse.set(course);await this.loadHomework(0);}
  async loadHomework(page:number):Promise<void>{const course=this.selectedCourse(),room=this.selectedClass();if(!course||!room)return;this.selectedHomework.set(null);this.homework.set([]);this.submissions.set([]);this.homeworkTotal.set(0);this.homeworkPage.set(page);this.loading.set(true);this.error.set('');try{const result=await firstValueFrom(this.http.get<PageResult<Homework>>('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/courses/'+encodeURIComponent(course.courseId)+'/homework',{params:{page,size:this.homeworkSize()}}));this.homework.set(result.items);this.homeworkTotal.set(result.totalElements);}catch{this.error.set('دریافت تکالیف درس ناموفق بود.');}finally{this.loading.set(false);}}
  async createMission():Promise<void>{const room=this.selectedClass(),course=this.selectedCourse(),title=this.missionTitle().trim(),description=this.missionDescription().trim(),points=this.missionPoints(),minPercent=this.missionMinPercent(),raw=this.missionDueAt(),editing=this.editingMissionId();if(!room||!course||!title||!description||!Number.isInteger(points)||points<1||points>1000||!Number.isInteger(minPercent)||minPercent<0||minPercent>100||(!raw&&this.missionCloseAtDue())){this.error.set('عنوان، شرح، امتیاز و شرایط مهلت را بررسی کنید.');return;}let dueAt:string|null=null;if(raw){const date=new Date(raw);if(!Number.isFinite(date.getTime())||date.getTime()<=Date.now()){this.error.set('مهلت باید در آینده باشد.');return;}dueAt=date.toISOString();}this.loading.set(true);this.error.set('');this.message.set('');const body={title,description,points,dueAt,minPercent,targetSubject:this.missionTarget()||null,closeAtDue:this.missionCloseAtDue()};try{if(editing)await firstValueFrom(this.http.put('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/missions/'+encodeURIComponent(editing),body));else await firstValueFrom(this.http.post('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/courses/'+encodeURIComponent(course.courseId)+'/missions',body));this.resetMission();await this.loadHomework(0);this.message.set(editing?'تغییرات مأموریت ذخیره شد.':'مأموریت ایجاد شد.');}catch{this.error.set('ذخیره ناموفق بود؛ مأموریت دارای پاسخ یا پیوست قابل ویرایش نیست.');}finally{this.loading.set(false);}}
  resetMission():void{this.editingMissionId.set('');this.missionTitle.set('');this.missionDescription.set('');this.missionDueAt.set('');this.missionPoints.set(20);this.missionTarget.set('');this.missionMinPercent.set(0);this.missionCloseAtDue.set(false);}
  async editMission(item:Homework):Promise<void>{const room=this.selectedClass();if(!room)return;this.loading.set(true);this.error.set('');try{const mission=await firstValueFrom(this.http.get<{title:string;description:string;dueAt:string|null;points:number;targetSubject:string|null;minPercent:number;closeAtDue:boolean}>('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/missions/'+encodeURIComponent(item.id)));this.missionTitle.set(mission.title);this.missionDescription.set(mission.description);this.missionPoints.set(mission.points);this.missionTarget.set(mission.targetSubject||'');this.missionMinPercent.set(mission.minPercent);this.missionCloseAtDue.set(mission.closeAtDue);const date=mission.dueAt?new Date(mission.dueAt):null;this.missionDueAt.set(date?new Date(date.getTime()-date.getTimezoneOffset()*60000).toISOString().slice(0,16):'');this.editingMissionId.set(item.id);}catch{this.error.set('دریافت مأموریت ناموفق بود.');}finally{this.loading.set(false);}}
  async deleteMission(item:Homework):Promise<void>{const room=this.selectedClass();if(!room||!confirm('این مأموریت حذف شود؟'))return;this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.delete('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/missions/'+encodeURIComponent(item.id)));this.resetMission();await this.loadHomework(0);this.message.set('مأموریت حذف شد.');}catch{this.error.set('حذف ناموفق بود؛ مأموریت دارای پاسخ یا پیوست قابل حذف نیست.');}finally{this.loading.set(false);}}
  async createHomework():Promise<void>{
    const course=this.selectedCourse();
    const title=this.newTitle().trim(),description=this.newDescription().trim(),rawDueAt=this.newDueAt();
    if(!course||!title||!description){this.error.set('عنوان و شرح تکلیف را تکمیل کنید.');return;}
    let dueAt:string|null=null;
    if(rawDueAt){const parsed=new Date(rawDueAt);if(!Number.isFinite(parsed.getTime())||parsed.getTime()<=Date.now()){this.error.set('مهلت تحویل باید در آینده باشد.');return;}dueAt=parsed.toISOString();}
    this.loading.set(true);this.error.set('');this.message.set('');
    try{
      await firstValueFrom(this.http.post('/api/v1/teacher/courses/'+encodeURIComponent(course.courseId)+'/homework',{title,description,dueAt}));
      this.newTitle.set('');this.newDescription.set('');this.newDueAt.set('');
      await this.loadHomework(0);
      this.message.set('تکلیف جدید ایجاد شد.');
    }catch{this.error.set('ایجاد تکلیف ناموفق بود؛ فقط برای درس‌های کلاس تحت مسئولیت خود دسترسی دارید.');}
    finally{this.loading.set(false);}
  }
  async selectHomework(item:Homework):Promise<void>{this.selectedHomework.set(item);this.selectedMission.set(false);const room=this.selectedClass();if(room)try{await firstValueFrom(this.http.get('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/missions/'+encodeURIComponent(item.id)));this.selectedMission.set(true);}catch{}await this.loadSubmissions(0);}
  async loadSubmissions(page:number):Promise<void>{const classroom=this.selectedClass(),item=this.selectedHomework();if(!classroom||!item)return;this.submissions.set([]);this.submissionTotal.set(0);this.submissionPage.set(page);this.loading.set(true);this.error.set('');try{const result=await firstValueFrom(this.http.get<PageResult<Submission>>('/api/v1/teacher/homework/'+encodeURIComponent(item.id)+'/submissions',{params:{classId:classroom.id,page,size:this.submissionSize()}}));this.submissions.set(result.items);this.submissionTotal.set(result.totalElements);const files=await firstValueFrom(this.http.get<AttachmentMetadata[]>('/api/v1/teacher/homework/'+encodeURIComponent(item.id)+'/attachments',{params:{classId:classroom.id}}));this.attachments.set(Object.fromEntries(files.map(file=>[file.learnerSubject,file])));}catch{this.error.set('دریافت پاسخ‌های دانش‌آموزان ناموفق بود.');}finally{this.loading.set(false);}}
  formatSize(bytes:number):string{return (bytes/1024/1024).toFixed(2)+' مگابایت';}
  async downloadAttachment(item:Homework,sub:Submission):Promise<void>{const room=this.selectedClass();if(!room)return;this.loading.set(true);this.error.set('');try{const blob=await firstValueFrom(this.http.get('/api/v1/teacher/homework/'+encodeURIComponent(item.id)+'/submissions/'+encodeURIComponent(sub.id)+'/attachment',{params:{classId:room.id},responseType:'blob'}));const url=URL.createObjectURL(blob);const link=document.createElement('a');link.href=url;link.download=this.attachments()[sub.learnerSubject]?.fileName??'homework-attachment';link.click();URL.revokeObjectURL(url);}catch{this.error.set('دریافت فایل دانش‌آموز ناموفق بود.');}finally{this.loading.set(false);}}
  async publish(sub:Submission):Promise<void>{const room=this.selectedClass();if(!room||!this.publicationPermissions()[sub.id])return;this.loading.set(true);this.error.set('');this.message.set('');try{await firstValueFrom(this.http.put('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/student-lessons/'+encodeURIComponent(sub.id),{},{params:{permissionConfirmed:true}}));this.setPublicationPermission(sub.id,false);this.message.set('پاسخ و ویدئوی پیوست‌شده برای دانش‌آموزان همین کلاس منتشر شد.');}catch{this.error.set('انتشار ناموفق بود؛ پاسخ باید بررسی شده و متعلق به همین کلاس باشد.');}finally{this.loading.set(false);}}
  async unpublish(sub:Submission):Promise<void>{const room=this.selectedClass();if(!room)return;this.loading.set(true);this.error.set('');this.message.set('');try{await firstValueFrom(this.http.delete('/api/v1/teacher/classes/'+encodeURIComponent(room.id)+'/student-lessons/'+encodeURIComponent(sub.id)));this.message.set('انتشار متن متوقف شد.');}catch{this.error.set('توقف انتشار ناموفق بود؛ ممکن است متن در این کلاس منتشر نشده باشد.');}finally{this.loading.set(false);}}
  async review(item:Homework,sub:Submission,score:number,maxScore:number,feedback:string):Promise<void>{if(!Number.isFinite(score)||!Number.isFinite(maxScore)||score<0||maxScore<=0||score>maxScore){this.error.set('نمره باید بین صفر و حداکثر نمره باشد.');return;}this.loading.set(true);this.error.set('');this.message.set('');try{await firstValueFrom(this.http.put('/api/v1/teacher/homework/'+encodeURIComponent(item.id)+'/submissions/'+encodeURIComponent(sub.id)+'/review',{score,maxScore,feedback:feedback.trim()||null}));await this.loadSubmissions(this.submissionPage());this.message.set('ارزیابی پاسخ ثبت شد.');}catch{this.error.set('ثبت ارزیابی ناموفق بود؛ ممکن است دانش‌آموز عضو کلاس تحت مسئولیت شما نباشد.');}finally{this.loading.set(false);}}
}
