import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';
import { providePrimeNG } from 'primeng/config';
import Aura from '@primeuix/themes/aura';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { environment } from '../environments/environment'
import { MessageService } from 'primeng/api';
import { interceptor } from '../interceptors/interceptor';

export const appConfig: ApplicationConfig = {
    providers: [
        provideBrowserGlobalErrorListeners(),
        provideRouter(routes),
        MessageService,
        providePrimeNG({
            theme: {
                preset: Aura
            },
            license: environment.license
        }),
        provideHttpClient(
            withInterceptors([interceptor]),
        )
    ]
};