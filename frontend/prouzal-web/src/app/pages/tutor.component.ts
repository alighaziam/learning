import { Component, signal } from '@angular/core';

@Component({
  selector: 'pz-tutor', standalone: true,
  template: `
    <section class="panel tutor-panel" dir="rtl">
      <h1>✨ یار تمرین ریاضی</h1>
      <p>یک محاسبه با دو عدد بنویس تا جواب و روش آن را ببینی؛ مثلاً ۱۲ + ۵ یا ۸ × ۳.</p>
      <p>این ابزار چهار عمل اصلی را انجام می‌دهد و پاسخ‌گوی پرسش‌های عمومی یا هوش مصنوعی مولد نیست.</p>
      <form (submit)="solve(expression.value); $event.preventDefault()">
        <label for="expression">پرسش ریاضی</label>
        <input #expression id="expression" dir="auto" autocomplete="off" placeholder="مثلاً ۱۲ + ۵">
        <button class="btn btn-primary" type="submit">نمایش پاسخ</button>
      </form>
      @if (response()) { <div class="answer" role="status">{{response()}}</div> }
    </section>
  `,
  styles: [`.tutor-panel{max-width:760px;margin:auto;padding:2rem}.tutor-panel form{display:grid;gap:.75rem;margin-top:2rem}.tutor-panel input{padding:1rem;border:1px solid #aaa;border-radius:.75rem;font-size:1.2rem}.tutor-panel button{justify-self:start}.answer{margin-top:1.5rem;padding:1.25rem;border-radius:1rem;background:rgba(112,93,220,.12);line-height:2}`]
})
export class TutorComponent {
  readonly response = signal('');
  solve(input: string): void {
    const normalized = input.replace(/[۰-۹]/g, digit => String('۰۱۲۳۴۵۶۷۸۹'.indexOf(digit))).replace(/[٠-٩]/g, digit => String('٠١٢٣٤٥٦٧٨٩'.indexOf(digit))).replace(/−/g, '-');
    const match = normalized.match(/^\s*(-?\d{1,9}(?:\.\d{1,4})?)\s*([+\-*/×÷])\s*(-?\d{1,9}(?:\.\d{1,4})?)\s*=?\s*$/);
    if (!match) { this.response.set('لطفاً دو عدد و یکی از نشانه‌های +، −، × یا ÷ را وارد کن.'); return; }
    const left = Number(match[1]); const right = Number(match[3]); const operator = match[2];
    if ((operator === '/' || operator === '÷') && right === 0) { this.response.set('تقسیم بر صفر تعریف نشده است.'); return; }
    const result = operator === '+' ? left + right : operator === '-' ? left - right : operator === '*' || operator === '×' ? left * right : left / right;
    const operation = operator === '+' ? 'جمع' : operator === '-' ? 'تفریق' : operator === '*' || operator === '×' ? 'ضرب' : 'تقسیم';
    const formatted = new Intl.NumberFormat('fa-IR', { maximumFractionDigits: 6 }).format(result);
    this.response.set(`با ${operation} ${match[1]} و ${match[3]}، پاسخ ${formatted} می‌شود.`);
  }
}
