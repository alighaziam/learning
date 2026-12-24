import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, OnDestroy, ViewChild, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface OnlineSession {
  id:string; classroomId:string; courseId:string; title:string; roomName:string; status:'SCHEDULED'|'LIVE'|'ENDED';
  startsAt:string; endsAt:string; createdBy:string; participantCount:number;
}
interface SessionPage { content:OnlineSession[]; page:number; size:number; totalElements:number; }
interface ClassOption {classId:string;title:string;courses:{courseId:string;title:string}[];}
interface ClassOptionsPage {content:ClassOption[];totalElements:number;}
interface BreakoutRoom {id:string;title:string;roomName:string;learnerSubjects:string[];}
interface JoinResponse { serverUrl:string; token:string; roomName:string; tokenExpiresAt:string; }

@Component({
  selector:'pz-online-class',standalone:true,
  template:`
    <section class="online-page" dir="rtl">
      <header class="heading">
        <div><span class="eyebrow">کلاس تعاملی</span><h1>کلاس آنلاین</h1><p>جلسه زنده، ارتباط صوتی و تصویری و حضور و غیاب خودکار</p></div>
        <button class="btn btn-quiet" [disabled]="loading()" (click)="load()">به‌روزرسانی</button>
      </header>
      @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
      @if(message()){<p class="notice success" role="status">{{message()}}</p>}
      @if(!inRoom() && auth.hasRole('TEACHER')){
        <section class="panel create-panel">
          <div><h2>برنامه‌ریزی جلسه جدید</h2><p>جلسه به کلاس و درس اختصاص داده می‌شود و فقط اعضای همان کلاس می‌توانند وارد شوند.</p></div>
          <div class="form-grid">
            <label>کلاس درس<select [value]="classId()" (change)="selectClass($any($event.target).value)"><option value="">انتخاب کلاس</option>@for(option of classOptions();track option.classId){<option [value]="option.classId">{{option.title}}</option>}</select></label>
            <label>درس<select [value]="courseId()" (change)="courseId.set($any($event.target).value)" [disabled]="!selectedClass()"><option value="">انتخاب درس</option>@for(option of selectedClass()?.courses??[];track option.courseId){<option [value]="option.courseId">{{option.title}}</option>}</select></label>
            <label class="wide">عنوان جلسه<input maxlength="180" [value]="title()" (input)="title.set($any($event.target).value)" placeholder="مثلاً: ریاضی — فصل معادلات"></label>
            <label>شروع جلسه<input type="datetime-local" [value]="startsAt()" (input)="startsAt.set($any($event.target).value)"></label>
            <label>پایان جلسه<input type="datetime-local" [value]="endsAt()" (input)="endsAt.set($any($event.target).value)"></label>
          </div>
          <button class="btn btn-primary" [disabled]="loading()" (click)="create()">ثبت جلسه</button>
        </section>
      }
      @if(inRoom()){
        <section class="room-panel">
          <header class="room-heading"><div><span class="live-pill">● زنده</span><h2>{{activeSession()?.title}}</h2><small>اتاق امن {{activeSession()?.roomName}}</small></div><span class="participant-count">{{connectionStatus()}}</span></header>
          <div class="video-layout">
            <div class="video-main"><video #localVideo autoplay playsinline muted></video><span class="video-label">شما</span></div>
            <div #remoteVideos class="remote-videos"><div class="remote-empty">در انتظار ورود سایر شرکت‌کنندگان...</div></div>
          </div>
          <div class="controls">
            <button class="control" [class.off]="!micOn()" (click)="toggleMic()" [disabled]="busyRoom()">🎙 {{micOn()?'میکروفن روشن':'میکروفن خاموش'}}</button>
            <button class="control" [class.off]="!cameraOn()" (click)="toggleCamera()" [disabled]="busyRoom()">📷 {{cameraOn()?'دوربین روشن':'دوربین خاموش'}}</button>
            <button class="control" [class.off]="shareOn()" (click)="toggleScreenShare()" [disabled]="busyRoom()">🖥 {{shareOn()?'توقف اشتراک صفحه':'اشتراک صفحه'}}</button>
            <button class="control leave" (click)="leave()">خروج از کلاس</button>
            @if(auth.hasRole('TEACHER')){<button class="control end" (click)="endSession()">پایان جلسه برای همه</button>}
          </div>
          <section class="collaboration">
            <div class="tool-tabs"><button [class.selected]="activeTool()==='chat'" (click)="activeTool.set('chat')">گفت‌وگوی کلاس</button><button [class.selected]="activeTool()==='whiteboard'" (click)="showWhiteboard()">تخته هوشمند</button></div>
            @if(activeTool()==='chat'){
              <div class="chat-panel"><div class="chat-messages" aria-live="polite">@if(auth.hasRole('TEACHER') && chatMessages().length){<button class="control" (click)="clearChat()">پاک‌کردن گفت‌وگو</button>}@for(message of chatMessages();track message.id){<article class="chat-message"><div class="chat-message-head"><strong>{{message.sender}}</strong>@if(auth.hasRole('TEACHER')){<button class="chat-delete" (click)="deleteChatMessage(message.id)" aria-label="حذف پیام">حذف</button>}</div><p>{{message.text}}</p><small>{{timePart(message.sentAt)}}</small></article>}@empty{<p class="remote-empty">هنوز پیامی ارسال نشده است.</p>}</div><div class="chat-compose"><input maxlength="1000" [value]="chatDraft()" (input)="chatDraft.set($any($event.target).value)" (keydown.enter)="sendChat()" placeholder="پیام خود را بنویسید..."><button class="btn btn-primary" (click)="sendChat()" [disabled]="!chatDraft().trim()">ارسال</button></div></div>
            } @else {
              <div class="whiteboard-toolbar"><span>تخته مشترک · {{whiteboardStrokes().length}} حرکت</span><div class="whiteboard-actions"><button class="control" (click)="undoWhiteboard()" [disabled]="!whiteboardStrokes().length">واگرد</button><button class="control" (click)="exportWhiteboard()">دریافت تصویر</button><button class="control" (click)="clearWhiteboard()">پاک‌کردن تخته</button></div></div>
              <canvas #whiteboardCanvas width="1200" height="650" (pointerdown)="beginDrawing($event)" (pointermove)="continueDrawing($event)" (pointerup)="finishDrawing()" (pointercancel)="finishDrawing()" (pointerleave)="finishDrawing()"></canvas>
            }
          </section>
          <p class="room-hint">برای استفاده از دوربین و میکروفن، مجوز مرورگر را فعال کنید. اتصال رسانه و ابزارهای تعاملی از طریق سرور LiveKit انجام می‌شود.</p>
        </section>
      } @else {
        <section class="panel list-panel">
          <div class="list-heading"><div><h2>{{auth.hasRole('TEACHER')?'جلسه‌های کلاس‌های من':'جلسه‌های پیش‌روی من'}}</h2><p>جلسه‌های زمان‌بندی‌شده، در حال برگزاری و پایان‌یافته</p></div><span class="total">{{total()}} جلسه</span></div>
          <div class="session-search"><input aria-label="جست‌وجوی عنوان جلسه" placeholder="جست‌وجو در عنوان جلسه..." [value]="searchTerm()" (input)="searchTerm.set($any($event.target).value)" (keydown.enter)="searchSessions()"><button class="btn btn-quiet" (click)="searchSessions()" [disabled]="loading()">جست‌وجو</button><button class="btn btn-quiet" (click)="clearSearch()" [disabled]="loading() || !searchTerm()">پاک‌کردن</button></div>
          @if(loading()){<p class="muted">در حال دریافت جلسه‌ها...</p>}
          <div class="session-list">
            @for(item of sessions();track item.id){
              <article class="session-card">
                <div class="session-date"><strong>{{datePart(item.startsAt)}}</strong><span>{{timePart(item.startsAt)}}</span></div>
                <div class="session-info"><h3>{{item.title}}</h3><p>کلاس {{item.classroomId}} · درس {{item.courseId}}</p><small>{{datePart(item.startsAt)}}، {{timePart(item.startsAt)}} تا {{timePart(item.endsAt)}}</small></div>
                <div class="session-actions">
                  <span class="status" [class.live]="item.status==='LIVE'" [class.ended]="item.status==='ENDED'">{{statusLabel(item.status)}}</span>
                  @if(auth.hasRole('TEACHER') && item.status==='SCHEDULED'){<button class="btn btn-primary" [disabled]="loading()" (click)="start(item)">شروع کلاس</button>}
                  @if(item.status==='LIVE'){<button class="btn btn-primary" [disabled]="loading()" (click)="join(item)">ورود به کلاس</button>}
                  @if(auth.hasRole('TEACHER') && item.status==='LIVE'){<button class="btn btn-quiet" [disabled]="loading()" (click)="showParticipants(item)">حاضران ({{item.participantCount}})</button><button class="btn btn-quiet" [disabled]="loading()" (click)="loadBreakouts(item)">گروه‌های فرعی</button>}
                </div>
              </article>
            } @empty { @if(!loading()){<div class="empty"><span>🎥</span><strong>هنوز جلسه‌ای ثبت نشده است</strong><p>جلسه‌های آنلاین اینجا نمایش داده می‌شوند.</p></div>} }
          </div>
          @if(breakoutSession()){
            <section class="breakout-manager">
              <header><div><h3>گروه‌های کوچک: {{breakoutSession()?.title}}</h3><p>دانش‌آموزان را بین اتاق‌های فرعی تقسیم کنید؛ هر دانش‌آموز فقط به گروه اختصاص‌یافته دسترسی دارد.</p></div><button class="control" (click)="breakoutSession.set(null)">بستن</button></header>
              <div class="breakout-create"><input maxlength="120" placeholder="نام گروه جدید" [value]="breakoutTitle()" (input)="breakoutTitle.set($any($event.target).value)"><button class="btn btn-primary" (click)="createBreakout()" [disabled]="!breakoutTitle().trim()">ایجاد گروه</button></div>
              <div class="breakout-groups">@for(group of breakoutGroups();track group.id){<article><div><strong>{{group.title}}</strong><small>{{group.learnerSubjects.length}} دانش‌آموز</small></div><button class="control" (click)="editBreakout(group)">ویرایش اعضا</button><button class="control" (click)="join(breakoutSession()!,group.id)">ورود به گروه</button></article>}@empty{<p class="muted">هنوز گروهی ساخته نشده است.</p>}</div>
              <h4>فهرست دانش‌آموزان کلاس</h4><p class="muted">{{selectedBreakoutId()?'گروه انتخاب‌شده را با اعضای زیر به‌روزرسانی کنید.':'ابتدا گروهی را برای ویرایش انتخاب کنید.'}}</p>
              <div class="breakout-roster">@for(learner of classLearners();track learner){<label><input type="checkbox" [checked]="selectedLearners().includes(learner)" (change)="toggleLearner(learner,$any($event.target).checked)"><span>{{learner}}</span></label>}@empty{<p class="muted">دانش‌آموزی در این کلاس ثبت نشده است.</p>}</div><button class="btn btn-primary" (click)="saveBreakoutMembers()" [disabled]="!selectedBreakoutId()">ذخیره اعضای گروه انتخاب‌شده</button>
            </section>
          }
          <footer class="pagination"><button class="btn btn-quiet" [disabled]="page()===0 || loading()" (click)="changePage(page()-1)">قبلی</button><span>صفحه {{page()+1}} · {{total()}} جلسه</span><button class="btn btn-quiet" [disabled]="(page()+1)*20>=total() || loading()" (click)="changePage(page()+1)">بعدی</button></footer>
        </section>
      }
      @if(participants().length){<section class="panel participants"><h2>گزارش حضور جلسه</h2>@for(person of participants();track person.userSubject){<div class="person"><span>{{person.userSubject}}</span><span>{{person.leftAt?'خارج شده':'حاضر'}}</span><small>{{formatDuration(person.durationSeconds)}} · ورود {{formatDate(person.joinedAt)}}</small></div>}</section>}
    </section>
  `,
  styles:[`
    .online-page{display:grid;gap:1.2rem;color:var(--text,#172033)}.heading,.list-heading,.room-heading{display:flex;justify-content:space-between;align-items:center;gap:1rem}.heading h1{font-size:1.8rem;margin:.25rem 0}.heading p,.list-heading p,.create-panel p{color:var(--muted,#64748b);margin:.3rem 0}.eyebrow{font-size:.8rem;color:var(--primary,#2563eb);font-weight:700}.panel,.room-panel{background:var(--surface,#fff);border:1px solid var(--border,#dbe4ec);border-radius:16px;padding:1.2rem}.create-panel h2,.list-heading h2{margin:0 0 .4rem;font-size:1.15rem}.form-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.9rem;margin:1rem 0}.form-grid label{display:grid;gap:.4rem;font-size:.9rem;font-weight:600}.form-grid input,.form-grid select{width:100%;min-width:0;padding:.75rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.wide{grid-column:1/-1}.total{border-radius:20px;background:var(--surface-muted,#f1f5f9);padding:.5rem .8rem;font-size:.85rem}.session-search{display:flex;gap:.5rem;margin-top:1rem}.breakout-manager{margin-top:1rem;padding:1rem;border:1px solid #64748b;border-radius:12px;background:#0f172a;color:#f8fafc}.breakout-manager header,.breakout-groups article{display:flex;align-items:center;justify-content:space-between;gap:.7rem;flex-wrap:wrap}.breakout-manager p,.breakout-groups small{color:#cbd5e1}.breakout-create{display:flex;gap:.5rem;margin:1rem 0}.breakout-create input{flex:1;min-width:0;padding:.7rem;border-radius:8px;border:1px solid #64748b;background:#1e293b;color:white}.breakout-groups{display:grid;gap:.5rem}.breakout-groups article{padding:.7rem 0;border-top:1px solid #475569}.breakout-groups article div{display:grid;gap:.2rem}.breakout-roster{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:.5rem}.breakout-roster label{display:flex;gap:.5rem;align-items:center;padding:.5rem;background:#1e293b;border-radius:8px;overflow-wrap:anywhere}.session-search input{flex:1;min-width:0;padding:.7rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.session-list{display:grid;margin-top:1rem}.session-card{display:grid;grid-template-columns:76px minmax(0,1fr) auto;align-items:center;gap:1rem;padding:1rem 0;border-top:1px solid var(--border,#e2e8f0)}.session-date{display:grid;text-align:center;padding:.65rem .3rem;border-radius:10px;background:var(--surface-muted,#f1f5f9)}.session-date strong{font-size:.9rem}.session-date span,.session-info p,.session-info small,.muted,.room-hint{color:var(--muted,#64748b);font-size:.82rem}.session-info h3{margin:0 0 .25rem;font-size:1rem}.session-info p{margin:.2rem 0}.session-actions{display:flex;align-items:center;gap:.5rem;flex-wrap:wrap;justify-content:flex-end}.status{font-size:.78rem;border-radius:20px;padding:.35rem .65rem;background:#fef3c7;color:#92400e}.status.live,.live-pill{background:#dcfce7;color:#166534}.status.ended{background:#e2e8f0;color:#475569}.live-pill{border-radius:30px;padding:.3rem .6rem;font-size:.8rem}.pagination{display:flex;align-items:center;justify-content:space-between;padding-top:1rem;border-top:1px solid var(--border,#e2e8f0);font-size:.85rem}.empty{display:grid;justify-items:center;gap:.4rem;padding:3rem 1rem;color:var(--muted,#64748b)}.empty span{font-size:2rem}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}.room-panel{background:#111827;color:#f8fafc}.room-heading h2{margin:.6rem 0 .2rem}.room-heading small{color:#cbd5e1}.participant-count{font-size:.8rem;color:#cbd5e1}.video-layout{display:grid;grid-template-columns:minmax(0,2fr) minmax(220px,1fr);gap:1rem;margin:1rem 0}.video-main,.remote-videos{position:relative;min-height:300px;background:#020617;border-radius:12px;overflow:hidden}.video-main video{width:100%;height:100%;min-height:300px;object-fit:cover}.video-label{position:absolute;bottom:.8rem;right:.8rem;background:#0009;padding:.35rem .6rem;border-radius:8px}.remote-videos{display:grid;align-content:start;gap:.5rem;padding:.5rem}.remote-videos video{width:100%;border-radius:8px;background:#020617}.remote-empty{color:#94a3b8;text-align:center;padding:2rem .5rem;font-size:.85rem}.controls{display:flex;gap:.65rem;justify-content:center;flex-wrap:wrap}.control{border:1px solid #475569;background:#334155;color:white;border-radius:10px;padding:.7rem 1rem;cursor:pointer}.control.off{background:#7f1d1d}.control.leave{background:#475569}.control.end{background:#991b1b}.collaboration{margin-top:1.2rem;background:#1e293b;border:1px solid #475569;border-radius:12px;padding:1rem}.tool-tabs{display:flex;gap:.5rem;border-bottom:1px solid #475569;padding-bottom:.7rem}.tool-tabs button{border:0;border-radius:8px;padding:.6rem 1rem;background:transparent;color:#cbd5e1;cursor:pointer}.tool-tabs button.selected{background:#334155;color:white}.chat-panel{display:grid;grid-template-rows:minmax(120px,260px) auto;gap:.75rem;padding-top:.8rem}.chat-messages{overflow:auto;display:grid;align-content:start;gap:.5rem}.chat-message{background:#334155;padding:.65rem .8rem;border-radius:9px}.chat-message p{margin:.25rem 0;white-space:pre-wrap;overflow-wrap:anywhere}.chat-message-head{display:flex;justify-content:space-between;align-items:center}.chat-delete{border:0;background:transparent;color:#fca5a5;cursor:pointer;font-size:.75rem}.chat-message small{color:#cbd5e1}.chat-compose{display:flex;gap:.5rem}.chat-compose input{flex:1;min-width:0;border:1px solid #64748b;border-radius:8px;padding:.7rem;background:#0f172a;color:white}.whiteboard-toolbar{display:flex;justify-content:space-between;align-items:center;gap:.8rem;padding:.8rem 0;color:#cbd5e1;font-size:.85rem}.whiteboard-actions{display:flex;gap:.4rem;flex-wrap:wrap}.control:disabled{opacity:.45;cursor:not-allowed}.collaboration canvas{display:block;width:100%;height:auto;max-height:65vh;object-fit:contain;background:white;border-radius:8px;touch-action:none;cursor:crosshair}.room-hint{color:#cbd5e1;text-align:center}.participants .person{display:grid;grid-template-columns:1fr auto auto;gap:1rem;padding:.7rem 0;border-top:1px solid var(--border,#e2e8f0)}.participants .person small{color:var(--muted,#64748b)}@media(max-width:800px){.session-card{grid-template-columns:64px 1fr}.session-actions{grid-column:1/-1;justify-content:flex-start}.video-layout{grid-template-columns:1fr}.video-main,.remote-videos{min-height:220px}.form-grid{grid-template-columns:1fr}.wide{grid-column:auto}}@media(max-width:480px){.heading,.list-heading{align-items:flex-start}.session-card{gap:.65rem}.session-info p{overflow-wrap:anywhere}.controls{display:grid;grid-template-columns:1fr 1fr}}`]
})
export class OnlineClassComponent implements OnDestroy {
  readonly auth=inject(AuthService); private readonly http=inject(HttpClient);
  @ViewChild('localVideo') localVideo?:ElementRef<HTMLVideoElement>;
  @ViewChild('remoteVideos') remoteVideos?:ElementRef<HTMLDivElement>;
  @ViewChild('whiteboardCanvas') whiteboardCanvas?:ElementRef<HTMLCanvasElement>;
  readonly sessions=signal<OnlineSession[]>([]);readonly page=signal(0);readonly total=signal(0);
  readonly classId=signal('');readonly courseId=signal('');readonly title=signal('');
  readonly classOptions=signal<ClassOption[]>([]);
  selectedClass():ClassOption|undefined{return this.classOptions().find(option=>option.classId===this.classId());}readonly startsAt=signal('');readonly endsAt=signal('');
  readonly loading=signal(false);readonly error=signal('');readonly message=signal('');readonly inRoom=signal(false);
  readonly activeSession=signal<OnlineSession|null>(null);readonly participants=signal<{userSubject:string;role:string;joinedAt:string;leftAt:string|null;durationSeconds:number}[]>([]);
  readonly searchTerm=signal('');private appliedSearch='';
  readonly breakoutSession=signal<OnlineSession|null>(null);readonly breakoutGroups=signal<BreakoutRoom[]>([]);
  readonly classLearners=signal<string[]>([]);readonly breakoutTitle=signal('');readonly selectedLearners=signal<string[]>([]);readonly selectedBreakoutId=signal<string|null>(null);
  readonly connectionStatus=signal('در حال آماده‌سازی اتصال');
  readonly whiteboardStrokes=signal<{x:number;y:number}[][]>([]);
  readonly micOn=signal(true);readonly cameraOn=signal(true);readonly shareOn=signal(false);readonly busyRoom=signal(false);
  readonly activeTool=signal<'chat'|'whiteboard'>('chat');readonly chatDraft=signal('');
  readonly chatMessages=signal<{id:string;sender:string;text:string;sentAt:string}[]>([]);
  private drawing=false;private strokePoints:{x:number;y:number}[]=[];private intentionalDisconnect=false;
  private room:import('livekit-client').Room|null=null;private heartbeatTimer:ReturnType<typeof setInterval>|null=null;
  constructor(){void this.load();if(this.auth.hasRole('TEACHER'))void this.loadClassOptions();}
  ngOnDestroy():void{void this.disconnectRoom(true);}
  async loadClassOptions():Promise<void>{
    try{const result=await firstValueFrom(this.http.get<ClassOptionsPage>('/api/v1/teacher/online-class-options',{params:{page:0,size:100}}));this.classOptions.set(result.content);}
    catch{this.error.set('دریافت کلاس‌ها و درس‌های قابل انتخاب ناموفق بود.');}
  }
  selectClass(classId:string):void{this.classId.set(classId);this.courseId.set('');}
  async load():Promise<void>{
    this.loading.set(true);this.error.set('');
    try{const endpoint=this.auth.hasRole('TEACHER')?'/api/v1/teacher/online-sessions':'/api/v1/me/online-sessions';
      const params:Record<string,string|number>={page:this.page(),size:20};if(this.appliedSearch)params['q']=this.appliedSearch;
      const result=await firstValueFrom(this.http.get<SessionPage>(endpoint,{params}));
      this.sessions.set(result.content);this.total.set(result.totalElements);
    }catch{this.error.set('دریافت جلسه‌های آنلاین ناموفق بود.');}finally{this.loading.set(false);}
  }
  async changePage(next:number):Promise<void>{this.page.set(next);await this.load();}
  async searchSessions():Promise<void>{this.appliedSearch=this.searchTerm().trim();this.page.set(0);await this.load();}
  async clearSearch():Promise<void>{this.searchTerm.set('');this.appliedSearch='';this.page.set(0);await this.load();}
  async create():Promise<void>{
    if(!this.classId().trim()||!this.courseId().trim()||!this.title().trim()||!this.startsAt()||!this.endsAt()){this.error.set('همه اطلاعات جلسه را تکمیل کنید.');return;}
    const starts=new Date(this.startsAt()),ends=new Date(this.endsAt());if(Number.isNaN(starts.getTime())||Number.isNaN(ends.getTime())||ends<=starts){this.error.set('زمان پایان باید بعد از زمان شروع باشد.');return;}
    this.loading.set(true);this.error.set('');this.message.set('');
    try{await firstValueFrom(this.http.post('/api/v1/teacher/classes/'+encodeURIComponent(this.classId().trim())+'/online-sessions',{courseId:this.courseId().trim(),title:this.title().trim(),startsAt:starts.toISOString(),endsAt:ends.toISOString()}));this.title.set('');this.startsAt.set('');this.endsAt.set('');this.message.set('جلسه آنلاین برنامه‌ریزی شد.');await this.load();}
    catch{this.error.set('ثبت جلسه انجام نشد؛ شناسه کلاس و درس و عضویت معلم را بررسی کنید.');}finally{this.loading.set(false);}
  }
  async start(item:OnlineSession):Promise<void>{this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.post('/api/v1/teacher/online-sessions/'+item.id+'/start',{}));this.message.set('جلسه شروع شد.');await this.load();}catch{this.error.set('شروع جلسه ناموفق بود.');}finally{this.loading.set(false);}}
  async loadBreakouts(item:OnlineSession):Promise<void>{
    this.breakoutSession.set(item);this.selectedLearners.set([]);this.selectedBreakoutId.set(null);
    try{const [groups,learners]=await Promise.all([
      firstValueFrom(this.http.get<BreakoutRoom[]>('/api/v1/teacher/online-sessions/'+item.id+'/breakouts')),
      firstValueFrom(this.http.get<string[]>('/api/v1/teacher/online-sessions/'+item.id+'/learners'))
    ]);this.breakoutGroups.set(groups);this.classLearners.set(learners);}
    catch{this.error.set('دریافت گروه‌ها و فهرست دانش‌آموزان ناموفق بود.');}
  }
  async createBreakout():Promise<void>{
    const item=this.breakoutSession(),title=this.breakoutTitle().trim();if(!item||!title)return;
    try{await firstValueFrom(this.http.post('/api/v1/teacher/online-sessions/'+item.id+'/breakouts',{title}));this.breakoutTitle.set('');await this.loadBreakouts(item);}
    catch{this.error.set('ایجاد گروه فرعی ناموفق بود؛ نام گروه ممکن است تکراری باشد.');}
  }
  toggleLearner(subject:string,checked:boolean):void{this.selectedLearners.update(items=>checked?[...new Set([...items,subject])]:items.filter(item=>item!==subject));}
  editBreakout(group:BreakoutRoom):void{this.selectedBreakoutId.set(group.id);this.selectedLearners.set([...group.learnerSubjects]);}
  async saveBreakoutMembers():Promise<void>{
    const item=this.breakoutSession(),groupId=this.selectedBreakoutId();if(!item||!groupId)return;
    try{await firstValueFrom(this.http.put('/api/v1/teacher/online-sessions/'+item.id+'/breakouts/'+groupId+'/members',{learnerSubjects:this.selectedLearners()}));await this.loadBreakouts(item);this.message.set('تقسیم‌بندی دانش‌آموزان ذخیره شد.');}
    catch{this.error.set('ذخیره اعضای گروه ناموفق بود.');}
  }
  async join(item:OnlineSession,breakoutId?:string):Promise<void>{
    this.loading.set(true);this.error.set('');this.message.set('');this.chatMessages.set([]);this.whiteboardStrokes.set([]);this.participants.set([]);
    try{
      const access=await firstValueFrom(this.http.post<JoinResponse>('/api/v1/online-sessions/'+item.id+'/join',{},breakoutId?{params:{breakoutId}}:{}));
      const livekit=await import('livekit-client');
      this.intentionalDisconnect=false;const room=new livekit.Room({adaptiveStream:true,dynacast:true});this.room=room;this.activeSession.set(item);this.inRoom.set(true);
      await new Promise<void>(resolve=>requestAnimationFrame(()=>resolve()));
      room.on(livekit.RoomEvent.TrackSubscribed,(track,publication,participant)=>this.attachRemoteTrack(track,participant.identity));
      room.on(livekit.RoomEvent.TrackUnsubscribed,(track)=>track.detach().forEach(element=>element.remove()));
      room.on(livekit.RoomEvent.ParticipantDisconnected,participant=>this.removeParticipant(participant.identity));
      room.on(livekit.RoomEvent.Reconnecting,()=>{this.stopHeartbeat();this.connectionStatus.set('اتصال ناپایدار است؛ تلاش برای اتصال مجدد...');});
      room.on(livekit.RoomEvent.Reconnected,()=>{this.startHeartbeat(item.id);this.connectionStatus.set('اتصال برقرار است');this.message.set('اتصال کلاس بازیابی شد.');void this.publishRoomData({type:'whiteboard_request'});});
      room.on(livekit.RoomEvent.ConnectionQualityChanged,(quality,participant)=>{if(participant.identity===room.localParticipant.identity)this.connectionStatus.set('کیفیت اتصال: '+String(quality));});
      room.on(livekit.RoomEvent.Disconnected,()=>{if(this.intentionalDisconnect)return;this.stopHeartbeat();this.connectionStatus.set('ارتباط قطع شد؛ برای ورود دوباره اقدام کنید.');this.inRoom.set(false);this.room=null;this.activeSession.set(null);void firstValueFrom(this.http.post('/api/v1/online-sessions/'+item.id+'/leave',{})).finally(()=>void this.load());});

      room.on(livekit.RoomEvent.DataReceived,(payload,participant)=>this.handleData(payload,participant?.identity??'هم‌کلاسی'));
      await room.connect(access.serverUrl,access.token);
      this.startHeartbeat(item.id);
      this.connectionStatus.set('اتصال برقرار است');
      await this.publishRoomData({type:'whiteboard_request'});
      await room.localParticipant.setMicrophoneEnabled(true);
      await room.localParticipant.setCameraEnabled(true);
      this.micOn.set(true);this.cameraOn.set(true);
      for(const publication of room.localParticipant.videoTrackPublications.values()){if(publication.track&&this.localVideo?.nativeElement)publication.track.attach(this.localVideo.nativeElement);}
      this.message.set('به کلاس آنلاین متصل شدید.');
    }catch{await this.disconnectRoom(true);this.error.set('اتصال به کلاس برقرار نشد. مجوز دوربین و میکروفن و تنظیمات LiveKit را بررسی کنید.');}
    finally{this.loading.set(false);}
  }
  private attachRemoteTrack(track:import('livekit-client').Track,identity:string):void{
    if(!this.remoteVideos)return;
    const element=track.attach();element.dataset['participant']=identity;
    if(track.kind==='video'){(element as HTMLVideoElement).playsInline=true;(element as HTMLVideoElement).autoplay=true;}
    else (element as HTMLAudioElement).autoplay=true;
    this.remoteVideos.nativeElement.appendChild(element);
    const empty=this.remoteVideos.nativeElement.querySelector('.remote-empty');empty?.remove();
  }
  private removeParticipant(identity:string):void{this.remoteVideos?.nativeElement.querySelectorAll('[data-participant]').forEach(element=>{if((element as HTMLElement).dataset['participant']===identity)element.remove();});}

  private async publishRoomData(payload:unknown):Promise<void>{
    if(!this.room)return;
    const bytes=new TextEncoder().encode(JSON.stringify(payload));
    await this.room.localParticipant.publishData(bytes,{reliable:true,topic:'classroom'});
  }
  showWhiteboard():void{this.activeTool.set('whiteboard');requestAnimationFrame(()=>this.redrawWhiteboard());}
  async sendChat():Promise<void>{
    const value=this.chatDraft().trim();if(!value||!this.room)return;
    const message={type:'chat',id:crypto.randomUUID(),sender:'شما',text:value,sentAt:new Date().toISOString()};
    try{await this.publishRoomData(message);this.chatMessages.update(items=>[...items,message]);this.chatDraft.set('');}
    catch{this.error.set('ارسال پیام انجام نشد.');}
  }
  async deleteChatMessage(id:string):Promise<void>{try{await this.publishRoomData({type:'chat_delete',id});this.chatMessages.update(items=>items.filter(message=>message.id!==id));}catch{this.error.set('حذف پیام ارسال نشد.');}}
  async clearChat():Promise<void>{try{await this.publishRoomData({type:'chat_clear'});this.chatMessages.set([]);}catch{this.error.set('پاک‌کردن گفت‌وگو ارسال نشد.');}}
  private handleData(payload:Uint8Array,identity:string):void{
    try{
      const data=JSON.parse(new TextDecoder().decode(payload)) as {type:string;id?:string;text?:string;sentAt?:string;points?:{x:number;y:number}[]};
      if(data.type==='chat'&&data.text){this.chatMessages.update(items=>[...items,{id:data.id??crypto.randomUUID(),sender:identity,text:data.text??'',sentAt:data.sentAt??new Date().toISOString()}]);}
      if(identity===this.activeSession()?.createdBy&&data.type==='chat_delete'&&data.id){this.chatMessages.update(items=>items.filter(message=>message.id!==data.id));}
      if(identity===this.activeSession()?.createdBy&&data.type==='chat_clear'){this.chatMessages.set([]);}
      if(data.type==='stroke'&&data.points){this.whiteboardStrokes.update(items=>[...items,data.points!].slice(-200));this.drawRemoteStroke(data.points);}
      if(data.type==='whiteboard_snapshot'&&Array.isArray((data as any).strokes)){this.whiteboardStrokes.set((data as any).strokes);this.redrawWhiteboard();}
      if(data.type==='whiteboard_request')void this.publishRoomData({type:'whiteboard_snapshot',strokes:this.whiteboardStrokes()});
      if(data.type==='clear'||data.type==='whiteboard_snapshot'&&(data as any).strokes?.length===0){this.whiteboardStrokes.set([]);this.clearCanvasLocal();}
    }catch{this.error.set('داده تعاملی نامعتبر دریافت شد.');}
  }
  private canvasContext():CanvasRenderingContext2D|null{return this.whiteboardCanvas?.nativeElement.getContext('2d')??null;}
  private canvasPoint(event:PointerEvent):{x:number;y:number}{
    const canvas=this.whiteboardCanvas!.nativeElement,rect=canvas.getBoundingClientRect();
    return {x:Math.max(0,Math.min(1,(event.clientX-rect.left)/rect.width)),y:Math.max(0,Math.min(1,(event.clientY-rect.top)/rect.height))};
  }
  beginDrawing(event:PointerEvent):void{
    if(!this.inRoom()||!this.whiteboardCanvas)return;
    this.drawing=true;this.strokePoints=[this.canvasPoint(event)];this.whiteboardCanvas.nativeElement.setPointerCapture(event.pointerId);
  }
  continueDrawing(event:PointerEvent):void{
    if(!this.drawing)return;
    const point=this.canvasPoint(event),previous=this.strokePoints[this.strokePoints.length-1];this.strokePoints.push(point);
    this.drawLine(previous,point);
  }
  async finishDrawing():Promise<void>{
    if(!this.drawing)return;this.drawing=false;
    const points=this.strokePoints;this.strokePoints=[];
    if(points.length>1){this.whiteboardStrokes.update(items=>[...items,points].slice(-200));try{await this.publishRoomData({type:'stroke',points});}catch{this.error.set('ارسال تغییرات تخته انجام نشد.');}}
  }
  private drawLine(from:{x:number;y:number},to:{x:number;y:number}):void{
    const canvas=this.whiteboardCanvas?.nativeElement,ctx=this.canvasContext();if(!canvas||!ctx)return;
    ctx.strokeStyle='#1d4ed8';ctx.lineWidth=4;ctx.lineCap='round';ctx.beginPath();ctx.moveTo(from.x*canvas.width,from.y*canvas.height);ctx.lineTo(to.x*canvas.width,to.y*canvas.height);ctx.stroke();
  }
  private drawRemoteStroke(points:{x:number;y:number}[]):void{for(let i=1;i<points.length;i++)this.drawLine(points[i-1],points[i]);}
  private redrawWhiteboard():void{this.clearCanvasLocal();for(const stroke of this.whiteboardStrokes())this.drawRemoteStroke(stroke);}
  async undoWhiteboard():Promise<void>{const next=this.whiteboardStrokes().slice(0,-1);this.whiteboardStrokes.set(next);this.redrawWhiteboard();try{await this.publishRoomData({type:'whiteboard_snapshot',strokes:next});}catch{this.error.set('واگرد برای سایر شرکت‌کنندگان ارسال نشد.');}}
  exportWhiteboard():void{const canvas=this.whiteboardCanvas?.nativeElement;if(!canvas)return;const link=document.createElement('a');link.download='prouzal-class-whiteboard.png';link.href=canvas.toDataURL('image/png');link.click();}
  private clearCanvasLocal():void{const canvas=this.whiteboardCanvas?.nativeElement,ctx=this.canvasContext();if(canvas&&ctx)ctx.clearRect(0,0,canvas.width,canvas.height);}
  async clearWhiteboard():Promise<void>{this.whiteboardStrokes.set([]);this.clearCanvasLocal();try{await this.publishRoomData({type:'whiteboard_snapshot',strokes:[]});}catch{this.error.set('پاک‌کردن تخته برای دیگران ارسال نشد.');}}

  async toggleMic():Promise<void>{if(!this.room)return;const next=!this.micOn();await this.room.localParticipant.setMicrophoneEnabled(next);this.micOn.set(next);}
  async toggleCamera():Promise<void>{if(!this.room)return;const next=!this.cameraOn();await this.room.localParticipant.setCameraEnabled(next);this.cameraOn.set(next);}
  async toggleScreenShare():Promise<void>{if(!this.room)return;const next=!this.shareOn();try{await this.room.localParticipant.setScreenShareEnabled(next);this.shareOn.set(next);}catch{this.error.set('اشتراک صفحه در این مرورگر یا دستگاه در دسترس نیست.');}}
  async leave():Promise<void>{await this.disconnectRoom(true);this.message.set('از کلاس خارج شدید.');}
  async endSession():Promise<void>{const item=this.activeSession();if(!item)return;this.busyRoom.set(true);try{await firstValueFrom(this.http.post('/api/v1/teacher/online-sessions/'+item.id+'/end',{}));await this.disconnectRoom(true);this.message.set('جلسه برای همه پایان یافت.');await this.load();}catch{this.error.set('پایان جلسه ناموفق بود.');}finally{this.busyRoom.set(false);}}
  private startHeartbeat(sessionId:string):void{
    this.stopHeartbeat();
    this.heartbeatTimer=setInterval(()=>{void firstValueFrom(this.http.post('/api/v1/online-sessions/'+sessionId+'/heartbeat',{})).catch((failure:{status?:number})=>{if(failure.status===409){this.stopHeartbeat();this.connectionStatus.set('جلسه پایان یافته است.');void this.room?.disconnect();}else this.connectionStatus.set('ثبت پیوستگی حضور ناموفق بود؛ اتصال را بررسی کنید.');});},20000);
  }
  private stopHeartbeat():void{if(this.heartbeatTimer!==null){clearInterval(this.heartbeatTimer);this.heartbeatTimer=null;}}
  private async disconnectRoom(notify:boolean):Promise<void>{
    const item=this.activeSession();this.stopHeartbeat();try{this.intentionalDisconnect=true;await this.room?.disconnect();}catch{}this.room=null;
    this.localVideo?.nativeElement?.pause();if(this.localVideo?.nativeElement)this.localVideo.nativeElement.srcObject=null;
    this.remoteVideos?.nativeElement?.querySelectorAll('video,audio').forEach(element=>element.remove());
    if(notify&&item){try{await firstValueFrom(this.http.post('/api/v1/online-sessions/'+item.id+'/leave',{}));}catch{}}
    this.inRoom.set(false);this.activeSession.set(null);this.micOn.set(false);this.cameraOn.set(false);this.shareOn.set(false);
  }
  async showParticipants(item:OnlineSession):Promise<void>{try{this.participants.set(await firstValueFrom(this.http.get<{userSubject:string;role:string;joinedAt:string;leftAt:string|null;durationSeconds:number}[]>('/api/v1/teacher/online-sessions/'+item.id+'/participants')));}catch{this.error.set('دریافت گزارش حضور ناموفق بود.');}}
  statusLabel(status:string):string{return status==='LIVE'?'در حال برگزاری':status==='ENDED'?'پایان‌یافته':'برنامه‌ریزی‌شده';}
  datePart(value:string):string{return new Date(value).toLocaleDateString('fa-IR');}
  timePart(value:string):string{return new Date(value).toLocaleTimeString('fa-IR',{hour:'2-digit',minute:'2-digit'});}
  formatDate(value:string):string{return new Date(value).toLocaleString('fa-IR');}
  formatDuration(seconds:number):string{const minutes=Math.floor((seconds??0)/60);return minutes<60?minutes+' دقیقه':Math.floor(minutes/60)+' ساعت و '+minutes%60+' دقیقه';}
}
