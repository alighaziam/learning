import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface Enrollment { id: string; courseId: string; status: string; }
interface Certificate { id: string; enrollmentId: string; courseId: string; courseTitle: string; serialNumber: string; issuedAt: string; }

@Component({
  selector: 'pz-my-certificates',
  standalone: true,
  imports: [DatePipe],
  template: `
    <section class="panel" dir="rtl">
      <h1>🏅 گواهی‌های پایان دوره</h1>
      <p>پس از تکمیل همه درس‌های یک دوره، می‌توانی گواهی پایان آن را صادر و اعتبارش را بررسی کنی.</p>
      @if(error()){<p role="alert">{{error()}}</p>}
      @if(loading()){<p role="status">در حال دریافت اطلاعات...</p>}
      <h2>دوره‌های تکمیل‌شده</h2>
      @for(enrollment of completed();track enrollment.id){
        <div class="item">
          <div><strong>دوره {{enrollment.courseId}}</strong><small>ثبت‌نام: {{enrollment.id}}</small></div>
          <button class="btn btn-primary" [disabled]="loading()" (click)="issue(enrollment)">صدور گواهی</button>
        </div>
      } @empty { @if(!loading()){<p>هنوز دوره تکمیل‌شده‌ای برای صدور گواهی وجود ندارد.</p>} }
      <h2>گواهی‌های صادرشده</h2>
      @for(certificate of certificates();track certificate.id){
        <article class="certificate">
          <div class="seal">پ</div>
          <h3>گواهی پایان دوره</h3>
          <strong>{{certificate.courseTitle}}</strong>
          <p>تاریخ صدور: {{certificate.issuedAt | date:'yyyy/MM/dd'}}</p>
          <p>شناسه اعتبارسنجی: <code>{{certificate.serialNumber}}</code></p>
          <a [href]="verificationUrl(certificate.serialNumber)" target="_blank" rel="noopener">بررسی اعتبار گواهی</a>
        </article>
      } @empty { @if(!loading()){<p>گواهی صادرشده‌ای وجود ندارد.</p>} }
    </section>
  `,
  styles: [`
    .item{display:flex;align-items:center;justify-content:space-between;gap:1rem;padding:1rem;margin:.75rem 0;border:1px solid #d8e5ed;border-radius:12px}
    .item small{display:block;color:#64748b;margin-top:.4rem}
    .certificate{max-width:680px;margin:1rem auto;padding:2rem;text-align:center;border:3px double #b58b35;border-radius:18px;background:linear-gradient(135deg,#fffdf5,#f4f8fc)}
    .certificate h3{font-size:1.6rem;color:#765a1d}.certificate strong{font-size:1.2rem}.certificate code{direction:ltr;overflow-wrap:anywhere}
    .seal{margin:auto;border:2px solid #b58b35;border-radius:50%;width:48px;height:48px;display:grid;place-items:center;color:#765a1d;font-size:1.5rem}
  `]
})
export class MyCertificatesComponent {
  private readonly http = inject(HttpClient);
  readonly completed = signal<Enrollment[]>([]);
  readonly certificates = signal<Certificate[]>([]);
  readonly loading = signal(false);
  readonly error = signal('');

  constructor() { void this.refresh(); }

  async refresh(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try {
      const [enrollments, certificates] = await Promise.all([
        firstValueFrom(this.http.get<{items: Enrollment[]}>('/api/v1/me/learning/enrollments', {params:{status:'COMPLETED',page:0,size:100}})),
        firstValueFrom(this.http.get<Certificate[]>('/api/v1/me/certificates'))
      ]);
      this.completed.set(enrollments.items.filter(item => item.status === 'COMPLETED'));
      this.certificates.set(certificates);
    } catch { this.error.set('دریافت گواهی‌ها ناموفق بود.'); }
    finally { this.loading.set(false); }
  }

  async issue(enrollment: Enrollment): Promise<void> {
    this.loading.set(true); this.error.set('');
    try {
      await firstValueFrom(this.http.post<Certificate>(
        '/api/v1/me/certificates/enrollments/' + encodeURIComponent(enrollment.id), {}));
      await this.refresh();
    } catch { this.error.set('صدور گواهی انجام نشد؛ وضعیت تکمیل دوره را بررسی کن.'); }
    finally { this.loading.set(false); }
  }

  verificationUrl(serial: string): string {
    return '/api/v1/certificates/verify/' + encodeURIComponent(serial);
  }
}
