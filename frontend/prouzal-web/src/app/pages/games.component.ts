import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface GameResult { id?: string; grade: number; score: number; completedAt: string; durationSeconds?: number; }
interface GameHistoryResponse { items: GameResult[]; page: number; size: number; totalElements: number; totalPages: number; }

@Component({
  selector: 'pz-games',
  standalone: true,
  template: `
    <section class="panel game-panel" dir="rtl">
      <h1>🎮 شهر بازی ریاضی</h1>
      <p>با ده پرسش کوتاه، جمع و تفریق و ضرب را تمرین کن.</p>
      <label>پایه تحصیلی
        <select [value]="grade()" (change)="changeGrade(+$any($event.target).value)">
          @for (item of [1,2,3,4,5,6]; track item) { <option [value]="item">پایه {{item}}</option> }
        </select>
      </label>
      @if (finished()) {
        <div class="game-result" aria-live="polite"><h2>آفرین! تمرین تمام شد ⭐</h2><p>پاسخ درست: {{score()}} از ۱۰</p><p>{{storageError() || 'نتیجه روی همین دستگاه ذخیره شده است.'}}</p><button class="btn btn-primary" (click)="restart()">بازی دوباره</button></div>
      } @else {
        <p>پرسش {{questionNumber()}} از ۱۰ · امتیاز {{score()}}</p>
        <progress [value]="questionNumber() - 1" max="10" aria-label="پیشرفت بازی"></progress>
        <h2 class="question" dir="ltr">{{left()}} {{operator()}} {{right()}} = ؟</h2>
        <div class="answers">@for (option of options(); track option) { <button type="button" class="btn" [disabled]="answered()" (click)="answer(option)">{{option}}</button> }</div>
        @if (answered()) { <div aria-live="polite"><p>{{correct() ? 'آفرین، پاسخ درست است! 🌟' : 'پاسخ درست: ' + result()}}</p><button class="btn btn-primary" (click)="next()">{{questionNumber() === 10 ? 'دیدن نتیجه' : 'پرسش بعدی'}}</button></div> }
      }
      @if (history().length) {
        <section class="game-history" aria-label="سابقه بازی"><h2>سابقه تمرین در این دستگاه</h2>
          @for (item of history(); track $index) { <p>پایه {{item.grade}} · {{item.score}} از ۱۰ · {{formatDate(item.completedAt)}}</p> }
        </section>
      }
    </section>
  `,
  styles: [`
    .game-panel{max-width:760px;margin:auto;text-align:center;padding:2rem} label{display:flex;gap:.75rem;align-items:center;justify-content:center;margin:1.5rem} select{padding:.5rem;border-radius:.5rem} progress{width:min(100%,440px);height:1rem;accent-color:#6557d9}.question{font-size:2.5rem;margin:2rem}.answers{display:flex;flex-wrap:wrap;justify-content:center;gap:.75rem}.answers button{min-width:5rem;font-size:1.25rem}.game-result{padding:2rem}.game-history{margin-top:2rem;padding-top:1rem;border-top:1px solid #ddd}.game-history p{margin:.5rem}
  `]
})
export class GamesComponent {
  private readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private startedAt = Date.now();
  readonly grade = signal(1); readonly questionNumber = signal(1); readonly score = signal(0);
  readonly left = signal(0); readonly right = signal(0); readonly operator = signal('+');
  readonly result = signal(0); readonly options = signal<number[]>([]); readonly answered = signal(false);
  readonly correct = signal(false); readonly finished = signal(false);
  readonly history = signal<GameResult[]>([]); readonly storageError = signal('');
  constructor() { this.loadHistory(); this.generate(); void this.loadServerHistory(); }
  changeGrade(value: number): void { this.grade.set(value); this.restart(); }
  restart(): void { this.startedAt = Date.now(); this.questionNumber.set(1); this.score.set(0); this.finished.set(false); this.generate(); }
  answer(value: number): void { if (this.answered()) return; this.correct.set(value === this.result()); if (this.correct()) this.score.update(score => score + 1); this.answered.set(true); }
  next(): void { if (!this.answered() || this.finished()) return; if (this.questionNumber() === 10) { this.finished.set(true); void this.saveResult(); return; } this.questionNumber.update(value => value + 1); this.generate(); }
  formatDate(value: string): string { return new Intl.DateTimeFormat('fa-IR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)); }
  private storageKey(): string { return 'prouzal-game-history:' + encodeURIComponent(this.auth.subject ?? 'anonymous'); }
  private loadHistory(): void {
    try {
      const saved: unknown = JSON.parse(localStorage.getItem(this.storageKey()) ?? '[]');
      if (Array.isArray(saved)) this.history.set(saved.filter((item): item is GameResult => item && Number.isInteger(item.grade) && item.grade >= 1 && item.grade <= 6 && Number.isInteger(item.score) && item.score >= 0 && item.score <= 10 && typeof item.completedAt === 'string' && !Number.isNaN(Date.parse(item.completedAt))).slice(0, 10));
    } catch { this.storageError.set('سابقه محلی بازی در این دستگاه در دسترس نیست.'); }
  }
  private async loadServerHistory(): Promise<void> {
    if (!this.auth.authenticated) return;
    try {
      const result = await firstValueFrom(this.http.get<GameHistoryResponse>(
        '/api/v1/me/learning/games/math/sessions', { params: { page: 0, size: 10 } }));
      const serverIds = new Set(result.items.map(item => item.id).filter((id): id is string => !!id));
      const unsyncedLocal = this.history().filter(item => !item.id && !serverIds.has(item.id));
      const merged = [...result.items, ...unsyncedLocal]
        .sort((left, right) => Date.parse(right.completedAt) - Date.parse(left.completedAt)).slice(0, 10);
      this.history.set(merged);
      try { localStorage.setItem(this.storageKey(), JSON.stringify(merged)); } catch { /* Server history remains available. */ }
      this.storageError.set('');
    } catch {
      this.storageError.set('اتصال به سابقه حساب برقرار نشد؛ سابقه محلی نمایش داده می‌شود.');
    }
  }
  private async saveResult(): Promise<void> {
    const localResult: GameResult = {
      grade: this.grade(), score: this.score(),
      completedAt: new Date().toISOString(),
      durationSeconds: Math.min(3600, Math.max(0, Math.floor((Date.now() - this.startedAt) / 1000)))
    };
    const results = [localResult, ...this.history()].slice(0, 10);
    this.history.set(results);
    try { localStorage.setItem(this.storageKey(), JSON.stringify(results)); }
    catch { this.storageError.set('ذخیره محلی نتیجه ممکن نشد.'); }
    if (!this.auth.authenticated) {
      this.storageError.set('نتیجه فقط روی همین دستگاه ذخیره شد؛ برای همگام‌سازی وارد حساب شو.');
      return;
    }
    try {
      const saved = await firstValueFrom(this.http.post<GameResult>(
        '/api/v1/me/learning/games/math/sessions', {
          grade: localResult.grade, score: localResult.score, durationSeconds: localResult.durationSeconds
        }));
      const synced = [saved, ...this.history().filter(item => item !== localResult && item.id !== saved.id)].slice(0, 10);
      this.history.set(synced);
      try { localStorage.setItem(this.storageKey(), JSON.stringify(synced)); } catch { /* Server copy is authoritative. */ }
      this.storageError.set('نتیجه تمرین در حساب شما ذخیره شد.');
    } catch {
      this.storageError.set('نتیجه روی این دستگاه ذخیره شد؛ همگام‌سازی با حساب ناموفق بود.');
    }
  }
  private generate(): void {
    this.answered.set(false);
    const limit = this.grade() <= 2 ? 10 : this.grade() <= 4 ? 20 : 100;
    let left = Math.floor(Math.random() * limit) + 1;
    let right = Math.floor(Math.random() * limit) + 1;
    const operations = this.grade() >= 3 ? ['+', '−', '×'] : ['+', '−'];
    const operator = operations[Math.floor(Math.random() * operations.length)];
    if (operator === '×') { left = Math.floor(Math.random() * 10) + 1; right = Math.floor(Math.random() * 10) + 1; }
    if (operator === '−' && left < right) [left, right] = [right, left];
    const result = operator === '+' ? left + right : operator === '−' ? left - right : left * right;
    const answers = new Set<number>([result]);
    while (answers.size < 4) answers.add(Math.max(0, result + Math.floor(Math.random() * 11) - 5));
    this.left.set(left); this.right.set(right); this.operator.set(operator); this.result.set(result);
    this.options.set(Array.from(answers).sort(() => Math.random() - .5));
  }
}
