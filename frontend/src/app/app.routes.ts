import { Routes } from '@angular/router';
import { homePage } from './home-page/home-page';
import { activeSensors } from './view-active-sensors/view-active-sensors';
import { Dashboard } from './dashboard/dashboard';
import { Buildings } from './buildings/buildings';
import { SourceStatusPage } from './source-status/source-status';
import { Measurements } from './measurements/measurements';
import { Thresholds } from './thresholds/thresholds';
import { Anomalies } from './anomalies/anomalies';

export const routes: Routes = [
  { path: '', component: homePage, title: 'Home' },
  { path: 'active-sensors', component: activeSensors, title: 'Sensori-Attivi' },
  { path: 'dashboard', component: Dashboard, title: 'Dashboard' },
  { path: 'edifici', component: Buildings, title: 'Edifici e gruppi' },
  { path: 'stato-sorgenti', component: SourceStatusPage, title: 'Stato delle sorgenti' },
  { path: 'misure', component: Measurements, title: 'Misure' },
  { path: 'soglie', component: Thresholds, title: 'Soglie' },
  { path: 'anomalie', component: Anomalies, title: 'Anomalie' },
];
