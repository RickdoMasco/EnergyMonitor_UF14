import { HttpInterceptorFn } from '@angular/common/http';

/**
 * Funzione che intercetta ogni chiamata in uscita dal frontend e diretta verso il backend ed aggiunge nell'header il token JWT.
 *
 * @param req --> la richiesta "originale" che viene inviata dal componente (ad esempio "/api/simulators" dentro view-active-sensors.ts)
 * @param next --> la richiesta "modificata" che contiene il token dentro il suo header
 * @returns next, ovvero la richiesta modificata
 */
export const interceptor: HttpInterceptorFn = (req, next) => {
  //Accede al localstorage e preleva il token JWT salvato quando è stato fatto il login:
  const JWT = localStorage.getItem('token');

  if (!(JWT === null)) {
    //Controllo sulla presenza effettiva del token

    //Se il token è effettivamente presente, viene "modificata" la richiesta originale aggiungendo il JWT nell'header
    const newRequestWithJWT = req.clone({
      setHeaders: {
        Authorization: `Bearer ${JWT}`,
      },
    });

    return next(newRequestWithJWT); //Viene inoltrata la nuova richiesta al backend
  }

  /**
   * Altrimenti, se non è presente il token, viene comunque inoltrata la richiesta inziale:
   * questo permette a chi contatta l'endpoint di login (che non può avere il token poichè non è neancora autenticato)
   * di raggiungerlo
   */
  return next(req);
};
