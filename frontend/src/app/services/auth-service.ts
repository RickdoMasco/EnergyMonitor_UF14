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
     * Lettura del localstorage e restituzione dei ruoli in formato di  
     * di vettore, che siano presenti o meno.  
     * @returns un vettore, indipendentemente che il localstorage non contenga i ruoli o no. 
     */
    public readRolesFromStorage(): string[] {
        
        /**
         * Ricerca nel localstorage del valore associato a key:'roles'. 
         * Ora "raw" è tipizzata con: string | null
         */
        const raw = localStorage.getItem('roles'); 

        /**
         * Se "raw" è null viene restituito un vettore vuoto
         */
        if (raw === null) {
            return [];
        }

        /**
         * Se "raw" contiene una stringa: 
         */
        try {
            /**
             * .parse(raw) trasforma "raw" (che a questo punto contiene sicuramente una string) in un oggetto TS generico (controllato in seguito)
             * 
             * poichè parsed non è ancora chiaro che tipo di dato contenga, unknown permette
             * di contenere ogni tipo di dato: la validazione vera e propria viene eseguita in seguito
             */ 
            const parsed: unknown = JSON.parse(raw);

            /**
             * Viene controllato che parsed sia effettivamente un array (poichè dev'essere necessariamente un array per essere 
             * sfruttato dal signal); Se questo controllo restituisce true allora viene restituito il vettore parsed come array di stringhe, 
             * altrimenti viene restituito un vettore vuoto. 
             * 
             * In qualsiasi caso viene restituito un array, permettendo al signal di funzionare
             */
            return Array.isArray(parsed) ? (parsed as string[]) : [];
        } catch {
            /**
             * Il flusso rientra in questo blocco quando .parse(raw) non va a buon fine perché il testo 
             * che gli viene passato come parametro non è un JSON valido
            */
            return [];
        }
    }

    /**
     * Writable signal che permette all'header di mostrare in modo dinamico i ruoli dell'utente attualmente autenticato 
     */
    public userRoles = signal<string[] | null>(this.readRolesFromStorage());
    
    /**
     * Writable signal che permette all'header di mostrare in modo dinamico l'email dell'utente attualmente autenticato 
     */
    public userEmail = signal<string | null>(localStorage.getItem('email'));


    /**
     *1) Salva i ruoli nel localstorage
     *2) Assegna il valore appena salvato al signal (permettendo all'header di aggiornarsi in tempo reale)
     *
     *3) Salva il token nel localstorage
     *
     *4) Porta l'utente alla pagina principale
     * @param roles vettore dei ruoli
     * @param token firmato
     * @param email 
     */
    authenticate(roles: string[], token: string, email:string) {
        localStorage.setItem('roles', JSON.stringify(roles));
        this.userRoles.set(roles); 
        this.userEmail.set(email);

        localStorage.setItem('token', token)

        localStorage.setItem('email', email)

        if (localStorage.getItem('token') !== null){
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
        localStorage.removeItem('roles');
        localStorage.removeItem('email');
        this.userRoles.set(null);
        this.userEmail.set(null);
        this.router.navigate(['/'])
    }

    /**
     * Verifica se il token JWT è presente nel localstorage, quindi se l'utente è autenticato correttamente ed ha ricevuto il token.
     * @returns true se l'utente è autenticato
     * @returns false se l'utente non ha ancora ricevuto il token, ovvero perché la fase di autenticazione non è andata a buon fine 
     */
    checkToken(): boolean{
        if(!(localStorage.getItem('token') == null)){
            return true;
        } else {
            return false;
        }
    }
}