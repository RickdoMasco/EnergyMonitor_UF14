import { Component, inject, Optional, signal } from '@angular/core';
import { Router} from '@angular/router';
import { AuthService } from '../services/auth-service';

@Component({
  imports: [],
  selector: 'app-header',
  styleUrl: './header.css',
  templateUrl: './header.html',
})
export class Header {
    private authService = inject(AuthService)

    /**
     * Writable signal che contiente il valore del signal (relativo al ruolo) di authService
     */
    userRole = this.authService.userRole;

    /**
     * Writable signal che contiente il valore del signal di authService
     */
    userEmail = this.authService.userEmail;

    /**
     * Chiama AuthService
     */
    logout(){
        this.authService.clearAuth();
    }
}
