package it.energymonitor.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * JwtService: Service utilizzato per la creazione e la gestione dei JWT
 */
@Service 
public class JwtService {
    private final Key key;
	private final Long TTL;  //Rappresenta la durata (in secondi) del token

    public JwtService(
            @Value("${energymonitor.jwt.secret}") String chiave,
            @Value("${energymonitor.jwt.ttl-seconds}") Long TTL){
        this.key = Keys.hmacShaKeyFor(chiave.getBytes(StandardCharsets.UTF_8));
        this.TTL = TTL;
    }

    
   
    /**
     * Funzione che crea il JWT token
     * @param email estratto dal payload della richiesta POST fatta dal client in BackendService.java
     * @param role estratto dal payload della richiesta POST fatta dal client in BackendService.java
     * @return una String contenente la parte di token dove sono contenuti i dati relativi alla data di creazione e di scadenza del token, insieme al ruolo associato all'email
     *  
     */
    public String CreateJWT(String email, List<String> roles){
        Instant now = Instant.now(); 
        Instant expirationDate = now.plusSeconds(TTL); //il momento in cui il token non sarà più valido, ricavato dal momento in cui è stato creato sommato a il suo TTL

        return Jwts.builder()
            .subject(email)
            .issuedAt(Date.from(now))
            .expiration(Date.from(expirationDate))
            .claim("roles", roles)
            .signWith(key)
            .compact(); //trasforma il token appena creato in una String, in modo che possa essere restituito
    }



    /**
     * Funzione che controlla la validità del token quando viene inviato dal client (insieme al payload effettivo)
     * @param token (in formato String)
     * @return 
     */
    public Jws<Claims> parseAndValidate(String token){
        return Jwts.parser()
            .verifyWith((SecretKey)key) 
            .build()
            .parseSignedClaims(token);
    }


}
