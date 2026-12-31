package com.edu.edumeet.config.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

@Component
public class JwtService {
    @Value("${jwt.secret}")
    private String key;

    @Value("${jwt.expiration_time}")
    private long accessTokenExpTime;

    @Value("${jwt.refresh_expiration_time}")
    private long refreshTokenExpTime;

    private static final String MEMBER_ID_CLAIM = "memberId";
    private static final String TYPE_CLAIM = "typ";
    private static final String FAMILY_ID_CLAIM = "familyId";
    private static final String ACCESS_TYPE = "access";
    private static final String REFRESH_TYPE = "refresh";

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Long extractMemberId(String token) {
        return extractClaim(token, claims -> claims.get(MEMBER_ID_CLAIM, Long.class));
    }

    public String extractFamilyId(String token) {
        return extractClaim(token, claims -> claims.get(FAMILY_ID_CLAIM, String.class));
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String generateAccessToken(Long memberId, String email) {
        HashMap<String, Object> claims = new HashMap<>();
        claims.put(MEMBER_ID_CLAIM, memberId);
        claims.put(TYPE_CLAIM, ACCESS_TYPE);

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(email)
                .setIssuedAt(new Date(System.currentTimeMillis()))
                .setExpiration(new Date(System.currentTimeMillis() + accessTokenExpTime))
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    public String generateRefreshToken(Long memberId, String email) {
        return generateRefreshToken(memberId, email, UUID.randomUUID().toString());
    }

    public String generateRefreshToken(Long memberId, String email, String familyId) {
        HashMap<String, Object> claims = new HashMap<>();
        claims.put(MEMBER_ID_CLAIM, memberId);
        claims.put(TYPE_CLAIM, REFRESH_TYPE);
        claims.put(FAMILY_ID_CLAIM, familyId);

        return Jwts.builder()
                .setClaims(claims)
                .setId(UUID.randomUUID().toString())
                .setSubject(email)
                .setIssuedAt(new Date(System.currentTimeMillis()))
                .setExpiration(new Date(System.currentTimeMillis() + refreshTokenExpTime))
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    public long getAccessTokenExpTime() {
        return accessTokenExpTime;
    }

    public long getRefreshTokenExpTime() {
        return refreshTokenExpTime;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
    }

    public boolean isTokenValid(String token) {
        try {
            return !isTokenExpired(token);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isAccessToken(String token) {
        return ACCESS_TYPE.equals(extractType(token));
    }

    public boolean isRefreshToken(String token) {
        return REFRESH_TYPE.equals(extractType(token));
    }

    private String extractType(String token) {
        return extractClaim(token, claims -> claims.get(TYPE_CLAIM, String.class));
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSignInKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    private Key getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(key);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public Long getMemberIdFromToken(String token) {
        return extractMemberId(token);
    }
}
