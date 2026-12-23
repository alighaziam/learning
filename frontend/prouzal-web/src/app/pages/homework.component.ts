import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface Course { id: string; title: string; }
interface Homework { id: string; courseId: string; title: string; description: string; answer: string | null; }
interface Submission { learnerSubject: string; answer: string; }

@Component({
  selector:'pz-homework', standalone:true,
  template:`<section class="panel" dir="rtl"><h1>📚 تکلیف‌ها</h1>
    <p>دوره را انتخاب کنید. در این مرحله تحویل به صورت متن است.</p>
    @if(error()){<p role="alert">{{error()}}</p>}@if(message()){<p role="status">{{message()}}</p>}
    @if(loading()){<p role="status">در حال دریافت اطلاعات...</p>}
    <label>دوره <select [value]="courseId()" [disabled]="loading()" (change)="selectCourse($any($event.target).value)"><option value="">انتخاب دوره</option>@for(course of courses();track course.id){<option [value]="course.id">{{course.title}}</option>}</select></label>
    @if(auth.isAdmin && courseId()) {<div class="card"><h2>تعریف تکلیف</h2><label>عنوان <input maxlength="180" [value]="title()" (input)="title.set($any($event.target).value)"></label><label>شرح تکلیف <textarea maxlength="2000" [value]="description()" (input)="description.set($any($event.target).value)"></textarea></label><button class="btn btn-primary" [disabled]="loading()" (click)="create()">ثبت تکلیف</button></div>}
    @if(courseId()){<h2>تکلیف‌های دوره</h2><p>حداکثر ۱۰۰ تکلیف آخر نمایش داده می‌شود.</p>@for(item of homework();track item.id){<article class="card"><h3>{{item.title}}</h3><p class="text">{{item.description}}</p>@if(auth.isAdmin){<button class="btn btn-quiet" [disabled]="loading()" (click)="loadSubmissions(item.id)">مشاهده تحویل‌ها</button>@if(selectedHomework()===item.id){<h4>تحویل‌ها (حداکثر ۱۰۰ مورد آخر)</h4>@for(submission of submissions();track submission.learnerSubject){<div class="submission"><strong>{{submission.learnerSubject}}</strong><p class="text">{{submission.answer}}</p></div>}@empty{<p>هنوز تکلیفی تحویل نشده است.</p>}}}@else{<label>پاسخ شما<textarea maxlength="4000" [value]="answers()[item.id] ?? ''" (input)="setAnswer(item.id,$any($event.target).value)"></textarea></label><button class="btn btn-primary" [disabled]="loading()" (click)="submit(item)">{{item.answer ? 'به‌روزرسانی پاسخ' : 'تحویل تکلیف'}}</button>@if(item.answer){<small>پاسخ قبلاً تحویل داده شده است.</small>}}</article>}@empty{@if(!loading()){<p>تکلیفی برای این دوره ثبت نشده است.</p>}}}
  </section>`,
  styles:[`.card{border:1px solid #d7e3eb;border-radius:14px;padding:1rem;margin:1rem 0}label{display:block;margin:.8rem 0}textarea{display:block;width:100%;min-height:90px}input,select{max-width:100%}.text{white-space:pre-wrap}.submission{border-top:1px solid #ddd;padding:.7rem 0}small{display:block;margin:.5rem 0}`]
})
export class HomeworkComponent {
  readonly auth=inject(AuthService); private readonly http=inject(HttpClient);
  readonly courses=signal<Course[]>([]); readonly courseId=signal(''); readonly homework=signal<Homework[]>([]); readonly answers=signal<Record<string,string|undefined>>({});
  readonly selectedHomework=signal(''); readonly submissions=signal<Submission[]>([]); readonly title=signal(''); readonly description=signal('');
  readonly loading=signal(false); readonly error=signal(''); readonly message=signal('');
  constructor(){void this.loadCourses();}
  async loadCourses():Promise<void>{this.loading.set(true);try{if(this.auth.isAdmin){const result=await firstValueFrom(this.http.get<{content:{id:string;title:string;status:string}[]}>('/api/v1/admin/catalog/courses',{params:{size:100,status:'PUBLISHED'}}));this.courses.set(result.content.filter(item=>item.status==='PUBLISHED').map(item=>({id:item.id,title:item.title})));}else{const result=await firstValueFrom(this.http.get<{items:{id:string;courseId:string;status:string}[]}>('/api/v1/me/learning/enrollments',{params:{size:100}}));this.courses.set(result.items.filter(item=>item.status!=='CANCELLED').map(item=>({id:item.courseId,title:'دوره '+item.courseId})));}}catch{this.error.set('دریافت دوره‌ها ناموفق بود.');}finally{this.loading.set(false);}}
  async selectCourse(id:string):Promise<void>{this.courseId.set(id);this.homework.set([]);this.selectedHomework.set('');this.message.set('');if(id)await this.load();}
  async load():Promise<void>{this.loading.set(true);this.error.set('');try{const prefix=this.auth.isAdmin?'/api/v1/admin/courses/':'/api/v1/me/courses/';const items=await firstValueFrom(this.http.get<Homework[]>(prefix+encodeURIComponent(this.courseId())+'/homework'));this.homework.set(items);this.answers.set(Object.fromEntries(items.map(item=>[item.id,item.answer??''])));}catch{this.error.set('دریافت تکلیف‌ها ناموفق بود.');}finally{this.loading.set(false);}}
  setAnswer(id:string,value:string):void{this.answers.update(current=>({...current,[id]:value}));}
  async create():Promise<void>{if(!this.title().trim()||!this.description().trim()){this.error.set('عنوان و شرح تکلیف را وارد کنید.');return;}this.loading.set(true);this.error.set('');this.message.set('');try{await firstValueFrom(this.http.post('/api/v1/admin/courses/'+encodeURIComponent(this.courseId())+'/homework',{title:this.title().trim(),description:this.description().trim()}));this.title.set('');this.description.set('');await this.load();this.message.set('تکلیف ثبت شد.');}catch{this.error.set('ثبت تکلیف ناموفق بود.');}finally{this.loading.set(false);}}
  async submit(item:Homework):Promise<void>{const answer=this.answers()[item.id]?.trim();if(!answer){this.error.set('پاسخ خود را وارد کنید.');return;}this.loading.set(true);this.error.set('');this.message.set('');try{await firstValueFrom(this.http.put('/api/v1/me/courses/'+encodeURIComponent(this.courseId())+'/homework/'+encodeURIComponent(item.id)+'/submission',{answer}));await this.load();this.message.set('پاسخ شما ثبت شد.');}catch{this.error.set('تحویل تکلیف ناموفق بود.');}finally{this.loading.set(false);}}
  async loadSubmissions(id:string):Promise<void>{this.loading.set(true);this.error.set('');this.selectedHomework.set('');try{this.submissions.set(await firstValueFrom(this.http.get<Submission[]>('/api/v1/admin/homework/'+encodeURIComponent(id)+'/submissions')));this.selectedHomework.set(id);}catch{this.error.set('دریافت تحویل‌ها ناموفق بود.');}finally{this.loading.set(false);}}
}
