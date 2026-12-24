import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, OnDestroy, ViewChild, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface OnlineSession {
  id:string; classroomId:string; courseId:string; title:string; roomName:string; status:'SCHEDULED'|'LIVE'|'ENDED';
  startsAt:string; endsAt:string; createdBy:string; participantCount:number;
}
interface SessionPage { content:OnlineSession[]; page:number; size:number; totalElements:number; }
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
            <label>شناسه کلاس<input [value]="classId()" (input)="classId.set($any($event.target).value)" placeholder="شناسه کلاس (UUID)"></label>
            <label>شناسه درس<input [value]="courseId()" (input)="courseId.set($any($event.target).value)" placeholder="شناسه درس (UUID)"></label>
            <label class="wide">عنوان جلسه<input maxlength="180" [value]="title()" (input)="title.set($any($event.target).value)" placeholder="مثلاً: ریاضی — فصل معادلات"></label>
            <label>شروع جلسه<input type="datetime-local" [value]="startsAt()" (input)="startsAt.set($any($event.target).value)"></label>
            <label>پایان جلسه<input type="datetime-local" [value]="endsAt()" (input)="endsAt.set($any($event.target).value)"></label>
          </div>
          <button class="btn btn-primary" [disabled]="loading()" (click)="create()">ثبت جلسه</button>
        </section>
      }
      @if(inRoom()){
        <section class="room-panel">
          <header class="room-heading"><div><span class="live-pill">● زنده</span><h2>{{activeSession()?.title}}</h2><small>اتاق امن {{activeSession()?.roomName}}</small></div><span class="participant-count">کلاس در حال برگزاری</span></header>
          <div class="video-layout">
            <div class="video-main"><video #localVideo autoplay playsinline muted></video><span class="video-label">شما</span></div>
            <div #remoteVideos class="remote-videos"><div class="remote-empty">در انتظار ورود سایر شرکت‌کنندگان...</div></div>
          </div>
          <div class="controls">
            <button class="control" [class.off]="!micOn()" (click)="toggleMic()" [disabled]="busyRoom()">🎙 {{micOn()?'میکروفن روشن':'میکروفن خاموش'}}</button>
            <button class="control" [class.off]="!cameraOn()" (click)="toggleCamera()" [disabled]="busyRoom()">📷 {{cameraOn()?'دوربین روشن':'دوربین خاموش'}}</button>
            <button class="control leave" (click)="leave()">خروج از کلاس</button>
            @if(auth.hasRole('TEACHER')){<button class="control end" (click)="endSession()">پایان جلسه برای همه</button>}
          </div>
          <p class="room-hint">برای استفاده از دوربین و میکروفن، مجوز مرورگر را فعال کنید. اتصال رسانه از طریق سرور LiveKit انجام می‌شود.</p>
        </section>
      } @else {
        <section class="panel list-panel">
          <div class="list-heading"><div><h2>{{auth.hasRole('TEACHER')?'جلسه‌های کلاس‌های من':'جلسه‌های پیش‌روی من'}}</h2><p>جلسه‌های زمان‌بندی‌شده، در حال برگزاری و پایان‌یافته</p></div><span class="total">{{total()}} جلسه</span></div>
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
                  @if(auth.hasRole('TEACHER') && item.status==='LIVE'){<button class="btn btn-quiet" [disabled]="loading()" (click)="showParticipants(item)">حاضران ({{item.participantCount}})</button>}
                </div>
              </article>
            } @empty { @if(!loading()){<div class="empty"><span>🎥</span><strong>هنوز جلسه‌ای ثبت نشده است</strong><p>جلسه‌های آنلاین اینجا نمایش داده می‌شوند.</p></div>} }
          </div>
          <footer class="pagination"><button class="btn btn-quiet" [disabled]="page()===0 || loading()" (click)="changePage(page()-1)">قبلی</button><span>صفحه {{page()+1}} · {{total()}} جلسه</span><button class="btn btn-quiet" [disabled]="(page()+1)*20>=total() || loading()" (click)="changePage(page()+1)">بعدی</button></footer>
        </section>
      }
      @if(participants().length){<section class="panel participants"><h2>گزارش حضور جلسه</h2>@for(person of participants();track person.userSubject){<div class="person"><span>{{person.userSubject}}</span><span>{{person.leftAt?'خارج شده':'حاضر'}}</span><small>{{formatDate(person.joinedAt)}}</small></div>}</section>}
    </section>
  `,
  styles:[`
    .online-page{display:grid;gap:1.2rem;color:var(--text,#172033)}.heading,.list-heading,.room-heading{display:flex;justify-content:space-between;align-items:center;gap:1rem}.heading h1{font-size:1.8rem;margin:.25rem 0}.heading p,.list-heading p,.create-panel p{color:var(--muted,#64748b);margin:.3rem 0}.eyebrow{font-size:.8rem;color:var(--primary,#2563eb);font-weight:700}.panel,.room-panel{background:var(--surface,#fff);border:1px solid var(--border,#dbe4ec);border-radius:16px;padding:1.2rem}.create-panel h2,.list-heading h2{margin:0 0 .4rem;font-size:1.15rem}.form-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.9rem;margin:1rem 0}.form-grid label{display:grid;gap:.4rem;font-size:.9rem;font-weight:600}.form-grid input{width:100%;min-width:0;padding:.75rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.wide{grid-column:1/-1}.total{border-radius:20px;background:var(--surface-muted,#f1f5f9);padding:.5rem .8rem;font-size:.85rem}.session-list{display:grid;margin-top:1rem}.session-card{display:grid;grid-template-columns:76px minmax(0,1fr) auto;align-items:center;gap:1rem;padding:1rem 0;border-top:1px solid var(--border,#e2e8f0)}.session-date{display:grid;text-align:center;padding:.65rem .3rem;border-radius:10px;background:var(--surface-muted,#f1f5f9)}.session-date strong{font-size:.9rem}.session-date span,.session-info p,.session-info small,.muted,.room-hint{color:var(--muted,#64748b);font-size:.82rem}.session-info h3{margin:0 0 .25rem;font-size:1rem}.session-info p{margin:.2rem 0}.session-actions{display:flex;align-items:center;gap:.5rem;flex-wrap:wrap;justify-content:flex-end}.status{font-size:.78rem;border-radius:20px;padding:.35rem .65rem;background:#fef3c7;color:#92400e}.status.live,.live-pill{background:#dcfce7;color:#166534}.status.ended{background:#e2e8f0;color:#475569}.live-pill{border-radius:30px;padding:.3rem .6rem;font-size:.8rem}.pagination{display:flex;align-items:center;justify-content:space-between;padding-top:1rem;border-top:1px solid var(--border,#e2e8f0);font-size:.85rem}.empty{display:grid;justify-items:center;gap:.4rem;padding:3rem 1rem;color:var(--muted,#64748b)}.empty span{font-size:2rem}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}.room-panel{background:#111827;color:#f8fafc}.room-heading h2{margin:.6rem 0 .2rem}.room-heading small{color:#cbd5e1}.participant-count{font-size:.8rem;color:#cbd5e1}.video-layout{display:grid;grid-template-columns:minmax(0,2fr) minmax(220px,1fr);gap:1rem;margin:1rem 0}.video-main,.remote-videos{position:relative;min-height:300px;background:#020617;border-radius:12px;overflow:hidden}.video-main video{width:100%;height:100%;min-height:300px;object-fit:cover}.video-label{position:absolute;bottom:.8rem;right:.8rem;background:#0009;padding:.35rem .6rem;border-radius:8px}.remote-videos{display:grid;align-content:start;gap:.5rem;padding:.5rem}.remote-videos video{width:100%;border-radius:8px;background:#020617}.remote-empty{color:#94a3b8;text-align:center;padding:2rem .5rem;font-size:.85rem}.controls{display:flex;gap:.65rem;justify-content:center;flex-wrap:wrap}.control{border:1px solid #475569;background:#334155;color:white;border-radius:10px;padding:.7rem 1rem;cursor:pointer}.control.off{background:#7f1d1d}.control.leave{background:#475569}.control.end{background:#991b1b}.room-hint{color:#cbd5e1;text-align:center}.participants .person{display:grid;grid-template-columns:1fr auto auto;gap:1rem;padding:.7rem 0;border-top:1px solid var(--border,#e2e8f0)}.participants .person small{color:var(--muted,#64748b)}@media(max-width:800px){.session-card{grid-template-columns:64px 1fr}.session-actions{grid-column:1/-1;justify-content:flex-start}.video-layout{grid-template-columns:1fr}.video-main,.remote-videos{min-height:220px}.form-grid{grid-template-columns:1fr}.wide{grid-column:auto}}@media(max-width:480px){.heading,.list-heading{align-items:flex-start}.session-card{gap:.65rem}.session-info p{overflow-wrap:anywhere}.controls{display:grid;grid-template-columns:1fr 1fr}}`]
})
export class OnlineClassComponent implements OnDestroy {
  readonly auth=inject(AuthService); private readonly http=inject(HttpClient);
  @ViewChild('localVideo') localVideo?:ElementRef<HTMLVideoElement>;
  @ViewChild('remoteVideos') remoteVideos?:ElementRef<HTMLDivElement>;
  readonly sessions=signal<OnlineSession[]>([]);readonly page=signal(0);readonly total=signal(0);
  readonly classId=signal('');readonly courseId=signal('');readonly title=signal('');readonly startsAt=signal('');readonly endsAt=signal('');
  readonly loading=signal(false);readonly error=signal('');readonly message=signal('');readonly inRoom=signal(false);
  readonly activeSession=signal<OnlineSession|null>(null);readonly participants=signal<{userSubject:string;role:string;joinedAt:string;leftAt:string|null}[]>([]);
  readonly micOn=signal(true);readonly cameraOn=signal(true);readonly busyRoom=signal(false);
  private room:import('livekit-client').Room|null=null;
  constructor(){void this.load();}
  ngOnDestroy():void{void this.disconnectRoom(false);}
  async load():Promise<void>{
    this.loading.set(true);this.error.set('');
    try{const endpoint=this.auth.hasRole('TEACHER')?'/api/v1/teacher/online-sessions':'/api/v1/me/online-sessions';
      const result=await firstValueFrom(this.http.get<SessionPage>(endpoint,{params:{page:this.page(),size:20}}));
      this.sessions.set(result.content);this.total.set(result.totalElements);
    }catch{this.error.set('دریافت جلسه‌های آنلاین ناموفق بود.');}finally{this.loading.set(false);}
  }
  async changePage(next:number):Promise<void>{this.page.set(next);await this.load();}
  async create():Promise<void>{
    if(!this.classId().trim()||!this.courseId().trim()||!this.title().trim()||!this.startsAt()||!this.endsAt()){this.error.set('همه اطلاعات جلسه را تکمیل کنید.');return;}
    const starts=new Date(this.startsAt()),ends=new Date(this.endsAt());if(Number.isNaN(starts.getTime())||Number.isNaN(ends.getTime())||ends<=starts){this.error.set('زمان پایان باید بعد از زمان شروع باشد.');return;}
    this.loading.set(true);this.error.set('');this.message.set('');
    try{await firstValueFrom(this.http.post('/api/v1/teacher/classes/'+encodeURIComponent(this.classId().trim())+'/online-sessions',{courseId:this.courseId().trim(),title:this.title().trim(),startsAt:starts.toISOString(),endsAt:ends.toISOString()}));this.title.set('');this.startsAt.set('');this.endsAt.set('');this.message.set('جلسه آنلاین برنامه‌ریزی شد.');await this.load();}
    catch{this.error.set('ثبت جلسه انجام نشد؛ شناسه کلاس و درس و عضویت معلم را بررسی کنید.');}finally{this.loading.set(false);}
  }
  async start(item:OnlineSession):Promise<void>{this.loading.set(true);this.error.set('');try{await firstValueFrom(this.http.post('/api/v1/teacher/online-sessions/'+item.id+'/start',{}));this.message.set('جلسه شروع شد.');await this.load();}catch{this.error.set('شروع جلسه ناموفق بود.');}finally{this.loading.set(false);}}
  async join(item:OnlineSession):Promise<void>{
    this.loading.set(true);this.error.set('');this.message.set('');
    try{
      const access=await firstValueFrom(this.http.post<JoinResponse>('/api/v1/online-sessions/'+item.id+'/join',{}));
      const livekit=await import('livekit-client');
      const room=new livekit.Room({adaptiveStream:true,dynacast:true});this.room=room;this.activeSession.set(item);
      room.on(livekit.RoomEvent.TrackSubscribed,(track,publication,participant)=>this.attachRemoteTrack(track,participant.identity));
      room.on(livekit.RoomEvent.TrackUnsubscribed,(track)=>track.detach().forEach(element=>element.remove()));
      room.on(livekit.RoomEvent.ParticipantDisconnected,participant=>this.removeParticipant(participant.identity));
      room.on(livekit.RoomEvent.Disconnected,()=>{this.inRoom.set(false);});
      await room.connect(access.serverUrl,access.token);
      await room.localParticipant.setMicrophoneEnabled(true);
      await room.localParticipant.setCameraEnabled(true);
      this.micOn.set(true);this.cameraOn.set(true);this.inRoom.set(true);
      for(const publication of room.localParticipant.videoTrackPublications.values()){if(publication.track&&this.localVideo?.nativeElement)publication.track.attach(this.localVideo.nativeElement);}
      for(const publication of room.localParticipant.audioTrackPublications.values()){if(publication.track){const audio=publication.track.attach();document.body.appendChild(audio);}}
      this.message.set('به کلاس آنلاین متصل شدید.');
    }catch{await this.disconnectRoom(false);this.error.set('اتصال به کلاس برقرار نشد. مجوز دوربین و میکروفن و تنظیمات LiveKit را بررسی کنید.');}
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
  async toggleMic():Promise<void>{if(!this.room)return;const next=!this.micOn();await this.room.localParticipant.setMicrophoneEnabled(next);this.micOn.set(next);}
  async toggleCamera():Promise<void>{if(!this.room)return;const next=!this.cameraOn();await this.room.localParticipant.setCameraEnabled(next);this.cameraOn.set(next);}
  async leave():Promise<void>{await this.disconnectRoom(true);this.message.set('از کلاس خارج شدید.');}
  async endSession():Promise<void>{const item=this.activeSession();if(!item)return;this.busyRoom.set(true);try{await firstValueFrom(this.http.post('/api/v1/teacher/online-sessions/'+item.id+'/end',{}));await this.disconnectRoom(true);this.message.set('جلسه برای همه پایان یافت.');await this.load();}catch{this.error.set('پایان جلسه ناموفق بود.');}finally{this.busyRoom.set(false);}}
  private async disconnectRoom(notify:boolean):Promise<void>{
    const item=this.activeSession();try{this.room?.disconnect();}catch{}this.room=null;
    this.localVideo?.nativeElement?.pause();if(this.localVideo?.nativeElement)this.localVideo.nativeElement.srcObject=null;
    this.remoteVideos?.nativeElement?.querySelectorAll('video,audio').forEach(element=>element.remove());
    if(notify&&item){try{await firstValueFrom(this.http.post('/api/v1/online-sessions/'+item.id+'/leave',{}));}catch{}}
    this.inRoom.set(false);this.activeSession.set(null);this.micOn.set(false);this.cameraOn.set(false);
  }
  async showParticipants(item:OnlineSession):Promise<void>{try{this.participants.set(await firstValueFrom(this.http.get<{userSubject:string;role:string;joinedAt:string;leftAt:string|null}[]>('/api/v1/teacher/online-sessions/'+item.id+'/participants')));}catch{this.error.set('دریافت گزارش حضور ناموفق بود.');}}
  statusLabel(status:string):string{return status==='LIVE'?'در حال برگزاری':status==='ENDED'?'پایان‌یافته':'برنامه‌ریزی‌شده';}
  datePart(value:string):string{return new Date(value).toLocaleDateString('fa-IR');}
  timePart(value:string):string{return new Date(value).toLocaleTimeString('fa-IR',{hour:'2-digit',minute:'2-digit'});}
  formatDate(value:string):string{return new Date(value).toLocaleString('fa-IR');}
}
