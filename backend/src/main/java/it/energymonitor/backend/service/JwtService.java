package it.energymonitor.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;

import org.springframework.stereotype.Service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * JwtService: Service utilizzato per la creazione e la gestione dei JWT
 */
@Service 
public class JwtService {
    private final Key key;
	private final Long TTL;  //Rappresenta la durata (in secondi) del token

    public JwtService(String chiave, Long TTL){
        this.key = Keys.hmacShaKeyFor(chiave.getBytes(StandardCharsets.UTF_8));
        this.TTL = TTL;
    }

    
   
    public String CreateJWT(String email, String role){
        Instant now = Instant.now(); 
        Instant expirationDate = now.plusSeconds(TTL); //il momento in cui il token non sarà più valido, ricavato dal momento in cui è stato creato sommato a il suo TTL

        return Jwts.builder()
            .subject(email)
            .issuedAt(Date.from(now))
            .expiration(Date.from(expirationDate))
            .claim("role", role)
            .signWith(key)
            .compact(); //trasforma il token appena creato in una String, in modo che possa essere restituito
    }


}
