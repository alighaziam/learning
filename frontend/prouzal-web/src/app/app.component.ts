import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { AppShellComponent } from './layout/app-shell.component';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'pz-root',
  standalone: true,
  imports: [RouterOutlet, AppShellComponent],
  template: '@if (auth.authenticated) { <pz-app-shell><router-outlet /></pz-app-shell> } @else { <router-outlet /> }'
})
export class AppComponent { readonly auth = inject(AuthService); }
