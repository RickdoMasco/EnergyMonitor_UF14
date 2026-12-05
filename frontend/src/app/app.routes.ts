import { Routes } from '@angular/router';
import { homePage } from './home-page/home-page';
import { activeSensors } from './view-active-sensors/view-active-sensors';
import { Dashboard } from './dashboard/dashboard';
import { AddNewUser } from './add-new-user/add-new-user';
import { Login } from './login/login';
import { loginGuard } from './guards/login-guard';
import { permissionGuard } from './guards/permission-guard';

export const routes: Routes = [
  { path: '', component: Login, title: 'Login' },

  { path: 'home', 
    component: homePage,
    canActivate: [loginGuard], 
    title: 'Home' },

  { path: 'active-sensors',
    component: activeSensors,
    canActivate: [permissionGuard],
    title: 'Sensori-Attivi' },

  { path: 'dashboard',
    component: Dashboard,
    canActivate: [permissionGuard],
    title: 'Dashboard' },


  { path: 'add-new-user', 
    component: AddNewUser, 
    canActivate: [permissionGuard],
    title: 'Nuovo utente' },
];
