import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { OnInit } from '@angular/core';
import { ButtonDirective } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { Router, RouterLink } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { CommonModule } from '@angular/common';
import { homePage } from '../home-page/home-page';
import { Ilogin } from '../interfaces/login.interface';
import { Ierror } from '../interfaces/ierror';
import { AuthService } from '../services/auth-service';

@Component({
  imports: [ReactiveFormsModule, FormsModule, InputTextModule, ButtonDirective, CommonModule],
  selector: 'app-login',
  styleUrl: './login.css',
  templateUrl: './login.html',
})
export class Login {
    private readonly fb = inject(FormBuilder);
    private readonly http = inject(HttpClient);
    private readonly router = inject(Router);
    private readonly messageService = inject(MessageService);

    private authService = inject(AuthService)

    formLogin = this.fb.group({
        email: ['', [Validators.email, Validators.required, Validators.minLength(1), Validators.maxLength(40)]],
        password: ['', [Validators.required, Validators.minLength(1)]],
    });

    /**
     * Chiama il metodo di authService (che si occuperà di gestire l'autenticazione)
     */
    submit(){
        this.http.post<Ilogin>('/api/login', this.formLogin.value).subscribe({
            next: (res: Ilogin) => {
                this.messageService.add({
                    severity: 'success',
                    summary: 'Login effettuato come: ' + res.roles + '!',
                    detail:'ciao ' + res.email + '!',
                    life: 6000
                });

                this.authService.authenticate(res.roles, res.accessToken, res.email)

            },
            error: (err: Ierror) => {
                this.messageService.add({
                    severity: 'error',
                    summary: '',
                    detail: err.error.errore || err.error.campi.email || err.error.campi.password, 
                    life: 6000
                });
                
            }
        });
    }


    /**
     * Gestione del caso in cui l'utente arrivi alla pagina di login anche se è già autenticato
     */

    userEmail = this.authService.userEmail;

    /**
     * Controlla se l'utente è già loggato per gestire correttamente la UI:
     */
    isUserLoggedIn(){
        return this.authService.checkToken()
    }

    /**
     * Quando viene cliccato "Rientra e continua sessione"
     */
    goToHome(){
        this.router.navigate(['home']);
    }

    /**
     * Quando viene cliccato "Logout ed esegui un nuovo accesso"
     */
    logout(){
        this.authService.clearAuth()
    }
}
