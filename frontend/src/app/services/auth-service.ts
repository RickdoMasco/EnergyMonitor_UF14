import { inject, Injectable, Service, signal } from '@angular/core';
import { Router } from '@angular/router';



/**
 * servizio in cui viene centralizzata la gestione dei token e le informazioni 
 * dell'utente da mostrare nell'UI (salvataggio dopo l'autenticazione e rimozione dopo il logout)
 */
@Service()
export class AuthService {
    private readonly router = inject(Router)

    /**
     * Writable signal che permette all'header di mostrare in modo dinamico il ruolo dell'utente attualmente autenticato 
     */
    public userRole = signal<string | null>(localStorage.getItem('role'));

    /**
     * Writable signal che permette all'header di mostrare in modo dinamico l'email dell'utente attualmente autenticato 
     */
    public userEmail = signal<string | null>(localStorage.getItem('email'));


    /**
     *1) Salva il ruolo nel localstorage
     *2) Assegna il valore appena salvato al signal (permettendo all'header di aggiornarsi in tempo reale)
     *
     *3) Salva il token nel localstorage
     *
     *4) Porta l'utente alla pagina principale
     * @param role passato dal componente di Login ()
     * @param token 
     */
    authenticate(role: string, token: string, email:string) {
        localStorage.setItem('role', role);
        this.userRole.set(role); 
        this.userEmail.set(email);

        localStorage.setItem('token', token)

        localStorage.setItem('email', email)

        if (localStorage.getItem('token') != null){
            this.router.navigate(['home']);
        }
    }


    /**
     * 1) Rimuove i dati relativi all'utente attuale (il suo JWT, il suo ruolo e la sua email) dal localstorage
     * 2) Modifica il valore contenuto nel signal, azzerandolo
     * 3) Riporta l'utente alla pagina di login 
     */
    clearAuth(){
        localStorage.removeItem('token');
        localStorage.removeItem('role');
        localStorage.removeItem('email');
        this.userRole.set(null);
        this.userEmail.set(null);
        this.router.navigate(['/'])
    }


    checkToken(){
        if(!(localStorage.getItem('token') == null)){
            return true;
        } else {
            return false;
        }
    }

    /**
     * Controlla l'esistenza del ruolo dell'utente attualmente autenticato dentro il localstorage, e se è presente, 
     * lo restituisce 
     */
    checkRole(){
        if(!(localStorage.getItem('role') == null)){
            return localStorage.getItem('role')
        } else {
            return false
        }
    }

}