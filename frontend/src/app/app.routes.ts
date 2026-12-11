import { Routes } from '@angular/router';
import { homePage } from './home-page/home-page';
import { activeSensors } from './view-active-sensors/view-active-sensors';
import { Dashboard } from './dashboard/dashboard';
import { AddNewUser } from './add-new-user/add-new-user';
import { Login } from './login/login';
import { loginGuard } from './guards/login-guard';
import { permissionGuard } from './guards/permission-guard';
import { Buildings } from './buildings/buildings';
import { SourceStatusPage } from './source-status/source-status';
import { Measurements } from './measurements/measurements';
import { Thresholds } from './thresholds/thresholds';
import { Anomalies } from './anomalies/anomalies';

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

  { path: 'edifici', 
    component: Buildings,
    canActivate: [permissionGuard], 
    title: 'Edifici e gruppi' 
  },

  { path: 'stato-sorgenti', 
    component: SourceStatusPage, 
    canActivate: [permissionGuard],
    title: 'Stato delle sorgenti' 
  },

  { path: 'misure', 
    component: Measurements, 
    canActivate: [permissionGuard],
    title: 'Misure' },

  { path: 'soglie',
    component: Thresholds, 
    canActivate: [permissionGuard],
    title: 'Soglie' 
  },

  { path: 'anomalie', 
    component: Anomalies, 
    canActivate: [permissionGuard],
    title: 'Anomalie' 
  },
];
