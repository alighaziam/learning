import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { AppShellComponent } from './layout/app-shell.component';

@Component({
  selector: 'pz-root',
  standalone: true,
  imports: [RouterOutlet, AppShellComponent],
  template: '<pz-app-shell><router-outlet /></pz-app-shell>'
})
export class AppComponent {}