import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth-service';
import { inject } from '@angular/core';

export const permissionGuard: CanActivateFn = (route, state) => {
    const authService = inject(AuthService);
    const router = inject(Router);

    /**
     * controllo se l'utente può visitare: /add-new-user
     */

    
    if(state.url == "/add-new-user"){
        if(authService.readRolesFromStorage().includes('Administrator')){
            return true
        }
        else {
            return router.navigate(['/home'])
        }
    }

    /**
     * controllo se l'utente può visitare: /active-sensors o /dashboard
     */
    if(state.url == "/active-sensors" || state.url == "/dashboard"){
        if(authService.readRolesFromStorage().includes('Administrator') || authService.readRolesFromStorage().includes('Manger') || authService.readRolesFromStorage().includes('Operator')){
            return true
        }
        else {
            return router.navigate(['/home'])
        }
    }
    return false 
};
