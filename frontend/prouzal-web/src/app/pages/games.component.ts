import { Component, inject, signal } from '@angular/core';
import { AuthService } from '../core/auth.service';

interface GameResult { grade: number; score: number; completedAt: string; }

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
  readonly grade = signal(1); readonly questionNumber = signal(1); readonly score = signal(0);
  readonly left = signal(0); readonly right = signal(0); readonly operator = signal('+');
  readonly result = signal(0); readonly options = signal<number[]>([]); readonly answered = signal(false);
  readonly correct = signal(false); readonly finished = signal(false);
  readonly history = signal<GameResult[]>([]); readonly storageError = signal('');
  constructor() { this.loadHistory(); this.generate(); }
  changeGrade(value: number): void { this.grade.set(value); this.restart(); }
  restart(): void { this.questionNumber.set(1); this.score.set(0); this.finished.set(false); this.generate(); }
  answer(value: number): void { if (this.answered()) return; this.correct.set(value === this.result()); if (this.correct()) this.score.update(score => score + 1); this.answered.set(true); }
  next(): void { if (!this.answered() || this.finished()) return; if (this.questionNumber() === 10) { this.finished.set(true); this.saveResult(); return; } this.questionNumber.update(value => value + 1); this.generate(); }
  formatDate(value: string): string { return new Intl.DateTimeFormat('fa-IR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)); }
  private storageKey(): string { return 'prouzal-game-history:' + encodeURIComponent(this.auth.subject ?? 'anonymous'); }
  private loadHistory(): void {
    try {
      const saved: unknown = JSON.parse(localStorage.getItem(this.storageKey()) ?? '[]');
      if (Array.isArray(saved)) this.history.set(saved.filter((item): item is GameResult => item && Number.isInteger(item.grade) && item.grade >= 1 && item.grade <= 6 && Number.isInteger(item.score) && item.score >= 0 && item.score <= 10 && typeof item.completedAt === 'string' && !Number.isNaN(Date.parse(item.completedAt))).slice(0, 10));
    } catch { this.storageError.set('سابقه بازی در این دستگاه در دسترس نیست.'); }
  }
  private saveResult(): void {
    const results = [{ grade: this.grade(), score: this.score(), completedAt: new Date().toISOString() }, ...this.history()].slice(0, 10);
    try { localStorage.setItem(this.storageKey(), JSON.stringify(results)); this.history.set(results); this.storageError.set(''); }
    catch { this.storageError.set('ذخیره نتیجه در این دستگاه ممکن نشد.'); }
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
