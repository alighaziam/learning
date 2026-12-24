import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface Classroom { id:string; title:string; gradeCode:string; learnerCount:number; }
interface ClassCourse { courseId:string; title:string; slug:string; status:string; }
interface AttendanceEntry { learnerSubject:string; status:string|null; note:string|null; markedAt:string|null; }
interface AttendanceView { sessionId:string|null; classroomId:string; courseId:string; date:string; learners:AttendanceEntry[]; }
interface AttendanceFormEntry { learnerSubject:string; status:string; note:string; markedAt:string|null; }

@Component({
  selector:'pz-teacher-attendance',standalone:true,imports:[DatePipe],
  template:`
    <div class="page-heading"><div><h1>حضور و غیاب کلاس‌ها</h1><p>ثبت و مشاهده وضعیت حضور دانش‌آموزان کلاس‌های تحت مسئولیت شما</p></div><button class="btn btn-quiet" [disabled]="loading()" (click)="loadAttendance()">بروزرسانی</button></div>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    @if(message()){<p class="notice success" role="status">{{message()}}</p>}
    <section class="panel filters">
      <label>کلاس
        <select [value]="classId()" (change)="selectClass($any($event.target).value)" [disabled]="loading()">
          <option value="">انتخاب کلاس</option>
          @for(room of classrooms();track room.id){<option [value]="room.id">{{room.title}} · {{room.gradeCode}}</option>}
        </select>
      </label>
      <label>درس
        <select [value]="courseId()" (change)="selectCourse($any($event.target).value)" [disabled]="loading() || !classId()">
          <option value="">انتخاب درس</option>
          @for(course of courses();track course.courseId){<option [value]="course.courseId">{{course.title}}</option>}
        </select>
      </label>
      <label>تاریخ حضور و غیاب
        <input type="date" [value]="date()" [max]="today" (change)="selectDate($any($event.target).value)" [disabled]="loading()">
      </label>
    </section>
    @if(classId() && courseId()){
      <section class="panel">
        <div class="list-heading"><div><h2>فهرست دانش‌آموزان</h2><p>{{learners().length}} دانش‌آموز · حاضر: {{count('PRESENT')}} · غایب: {{count('ABSENT')}} · تأخیر: {{count('LATE')}} · موجه: {{count('EXCUSED')}}</p></div><input class="search" type="search" placeholder="جست‌وجو در شناسه دانش‌آموز" [value]="search()" (input)="search.set($any($event.target).value)"></div>
        @if(loading()){<p>در حال دریافت اطلاعات...</p>}
        @for(item of filteredLearners();track item.learnerSubject){
          <div class="learner-row">
            <div class="learner-id"><strong>{{item.learnerSubject}}</strong><small>{{item.markedAt ? ('آخرین ثبت: '+(item.markedAt | date:'yyyy/MM/dd HH:mm')) : 'ثبت‌نشده'}}</small></div>
            <select [value]="item.status" (change)="setStatus(item.learnerSubject,$any($event.target).value)" [disabled]="loading()" aria-label="وضعیت حضور">
              <option value="">انتخاب وضعیت</option>
              <option value="PRESENT">حاضر</option><option value="ABSENT">غایب</option><option value="LATE">با تأخیر</option><option value="EXCUSED">غیبت موجه</option>
            </select>
            <input class="note" type="text" maxlength="1000" placeholder="توضیح (اختیاری)" [value]="item.note" (input)="setNote(item.learnerSubject,$any($event.target).value)" [disabled]="loading()">
          </div>
        } @empty { @if(!loading()){<p>دانش‌آموزی در این کلاس ثبت نشده است.</p>} }
        <div class="save-row"><span>{{unmarkedCount()}} مورد بدون تعیین وضعیت</span><button class="btn btn-primary" [disabled]="loading() || learners().length===0 || unmarkedCount()>0" (click)="save()">ذخیره حضور و غیاب</button></div>
      </section>
    } @else {
      <section class="panel empty"><p>برای مشاهده فهرست، ابتدا کلاس و سپس درس را انتخاب کنید.</p></section>
    }
  `,
  styles:[`
    .panel{margin-bottom:1rem}.filters{display:grid;grid-template-columns:repeat(3,minmax(180px,1fr));gap:1rem}.filters label{display:grid;gap:.45rem}.filters select,.filters input,.learner-row select,.learner-row input{width:100%;padding:.65rem;border:1px solid var(--border,#cbd5e1);border-radius:8px;background:var(--surface,#fff);color:inherit}
    .list-heading{display:flex;justify-content:space-between;align-items:end;gap:1rem;flex-wrap:wrap;margin-bottom:1rem}.list-heading h2{margin-bottom:.25rem}.list-heading p,.learner-id small{color:var(--muted,#64748b);font-size:.9rem}.search{max-width:320px}
    .learner-row{display:grid;grid-template-columns:minmax(150px,1fr) minmax(140px,.55fr) minmax(180px,1fr);gap:.8rem;align-items:center;padding:.7rem 0;border-bottom:1px solid var(--border,#e2e8f0)}.learner-id{display:grid;gap:.25rem;overflow-wrap:anywhere}.save-row{display:flex;justify-content:space-between;align-items:center;gap:1rem;margin-top:1.2rem;flex-wrap:wrap}.save-row span{color:var(--muted,#64748b)}
    .notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}.empty{text-align:center;padding:2rem}
    @media(max-width:760px){.filters{grid-template-columns:1fr}.learner-row{grid-template-columns:1fr 1fr}.learner-id{grid-column:1/-1}.note{grid-column:1/-1}.list-heading{align-items:stretch}.search{max-width:none}}
  `]
})
export class TeacherAttendanceComponent {
  private readonly http=inject(HttpClient);
  readonly classrooms=signal<Classroom[]>([]);
  readonly courses=signal<ClassCourse[]>([]);
  readonly learners=signal<AttendanceFormEntry[]>([]);
  readonly classId=signal('');
  readonly courseId=signal('');
  readonly date=signal(this.localToday());
  readonly search=signal('');
  readonly loading=signal(false);
  readonly error=signal('');
  readonly message=signal('');
  readonly today=this.localToday();

  constructor(){void this.loadClasses();}

  private localToday():string {
    const now=new Date();
    const year=now.getFullYear(),month=String(now.getMonth()+1).padStart(2,'0'),day=String(now.getDate()).padStart(2,'0');
    return year+'-'+month+'-'+day;
  }

  async loadClasses():Promise<void>{
    this.loading.set(true);this.error.set('');
    try{this.classrooms.set(await firstValueFrom(this.http.get<Classroom[]>('/api/v1/teacher/classes')));}
    catch{this.error.set('دریافت کلاس‌های شما ناموفق بود.');}
    finally{this.loading.set(false);}
  }

  async selectClass(id:string):Promise<void>{
    this.classId.set(id);this.courseId.set('');this.courses.set([]);this.learners.set([]);this.search.set('');
    if(!id)return;
    this.loading.set(true);this.error.set('');
    try{this.courses.set(await firstValueFrom(this.http.get<ClassCourse[]>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/courses')));}
    catch{this.error.set('دریافت درس‌های کلاس ناموفق بود.');}
    finally{this.loading.set(false);}
  }

  async selectCourse(id:string):Promise<void>{this.courseId.set(id);this.learners.set([]);if(id)await this.loadAttendance();}
  async selectDate(value:string):Promise<void>{this.date.set(value);if(this.courseId())await this.loadAttendance();}

  async loadAttendance():Promise<void>{
    const classId=this.classId(),courseId=this.courseId(),date=this.date();
    if(!classId||!courseId||!date)return;
    this.loading.set(true);this.error.set('');this.message.set('');
    try{
      const result=await firstValueFrom(this.http.get<AttendanceView>('/api/v1/teacher/classes/'+encodeURIComponent(classId)+'/attendance',{params:{courseId,date}}));
      this.learners.set(result.learners.map(item=>({learnerSubject:item.learnerSubject,status:item.status??'',note:item.note??'',markedAt:item.markedAt})));
    }catch{this.error.set('دریافت اطلاعات حضور و غیاب ناموفق بود.');}
    finally{this.loading.set(false);}
  }

  setStatus(subject:string,status:string):void{this.learners.update(items=>items.map(item=>item.learnerSubject===subject?{...item,status}:item));}
  setNote(subject:string,note:string):void{this.learners.update(items=>items.map(item=>item.learnerSubject===subject?{...item,note}:item));}
  filteredLearners():AttendanceFormEntry[]{const query=this.search().trim().toLowerCase();return query?this.learners().filter(item=>item.learnerSubject.toLowerCase().includes(query)):this.learners();}
  count(status:string):number{return this.learners().filter(item=>item.status===status).length;}
  unmarkedCount():number{return this.learners().filter(item=>!item.status).length;}

  async save():Promise<void>{
    if(this.unmarkedCount()>0){this.error.set('وضعیت حضور تمام دانش‌آموزان را مشخص کنید.');return;}
    this.loading.set(true);this.error.set('');this.message.set('');
    try{
      const result=await firstValueFrom(this.http.put<AttendanceView>('/api/v1/teacher/classes/'+encodeURIComponent(this.classId())+'/attendance',{
        courseId:this.courseId(),date:this.date(),records:this.learners().map(item=>({learnerSubject:item.learnerSubject,status:item.status,note:item.note.trim()||null}))
      }));
      this.learners.set(result.learners.map(item=>({learnerSubject:item.learnerSubject,status:item.status??'',note:item.note??'',markedAt:item.markedAt})));
      this.message.set('حضور و غیاب با موفقیت ذخیره شد.');
    }catch{this.error.set('ذخیره حضور و غیاب انجام نشد. دسترسی کلاس و عضویت دانش‌آموزان را بررسی کنید.');}
    finally{this.loading.set(false);}
  }
}
