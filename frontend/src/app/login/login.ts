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


    formLogin = this.fb.group({
        email: ['', [Validators.email, Validators.required, Validators.minLength(1), Validators.maxLength(40)]],
        password: ['', [Validators.required, Validators.minLength(1)]],
    });

    submit(){
        this.http.post<Ilogin>('/api/login', this.formLogin.value).subscribe({
            next: (res: Ilogin) => {
                this.messageService.add({
                    severity: 'success',
                    summary: 'Login effettuato come: ' + res.role + '!',
                    detail:'ciao ' + res.email + '!',
                    life: 6000
                });
                localStorage.setItem('token', res.accessToken)
                localStorage.setItem('role', res.role)
                this.router.navigate(['home']);
            },
            error: (err) => {
                console.error(err);
            }
        });
    }
}
