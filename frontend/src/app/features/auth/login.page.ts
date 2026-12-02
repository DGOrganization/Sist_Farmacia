import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { environment } from '../../../environments/environment';
import { mensajeError } from '../../core/models/api.models';
import { AuthService } from '../../core/services/auth.service';
import { Icon } from '../../shared/ui/icon';
import { ThemeToggle } from '../../shared/ui/theme-toggle';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, Icon, ThemeToggle],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login.page.html',
  styleUrl: './login.page.scss',
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly mostrarDemo = environment.mostrarUsuariosDemo;
  protected readonly usuariosDemo = ['admin', 'encargado.centro', 'cajero.centro', 'cajero.volante'];

  protected readonly form = inject(FormBuilder).nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(60)]],
    password: ['', [Validators.required, Validators.maxLength(100)]],
  });

  usarDemo(username: string): void {
    this.form.setValue({ username, password: 'Farmacia123!' });
  }

  enviar(): void {
    if (this.form.invalid || this.enviando()) {
      this.form.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    this.auth.login(this.form.getRawValue()).subscribe({
      next: () => this.router.navigate(['/']),
      error: (e) => {
        this.error.set(mensajeError(e, 'No se pudo iniciar sesión.'));
        this.enviando.set(false);
      },
    });
  }
}
