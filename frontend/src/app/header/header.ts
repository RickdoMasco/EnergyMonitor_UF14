import { Component, inject } from '@angular/core';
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
     * Writable signal che contiente il valore del signal (relativo ai ruoli) di authService
     */
    userRole = this.authService.userRoles;

    /**
     * Writable signal che contiente il valore del signal di authService
     */
    userEmail = this.authService.userEmail;

    
    //btnLogoutHidden: boolean = true;
    // a(){
    //     if(this.authService.userEmail() != null){
    //         this.btnLogoutVisible = true;
    //     }
    // }
    

    /**
     * Chiama AuthService
     */
    logout(){
        this.authService.clearAuth();
        //this.btnLogoutHidden = true
    }
}
