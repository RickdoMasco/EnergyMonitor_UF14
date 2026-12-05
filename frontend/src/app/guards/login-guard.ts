import { ActivatedRouteSnapshot, CanActivateFn, Router, RouterStateSnapshot } from '@angular/router';
import { AuthService } from '../services/auth-service';
import { inject, Injectable} from '@angular/core';


export const loginGuard: CanActivateFn = (
    route: ActivatedRouteSnapshot, 
    state: RouterStateSnapshot
    ) => {
        const authService = inject(AuthService);
        const router = inject(Router);

        if (authService.checkToken() == true){    
            return true;
        } else {
            return router.navigate(['/'])
        }
    };
