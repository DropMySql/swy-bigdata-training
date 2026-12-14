package com.bigdata.training.security;

import com.bigdata.training.common.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.List;

@Component
public class JwtTokenProvider {

    private final AppProperties properties;
    private Key signingKey;

    public JwtTokenProvider(AppProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        String secret = properties.getJwt().getSecret();
        if (!StringUtils.hasText(secret) || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET 长度必须不少于 32 个字节，请通过环境变量配置");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String createToken(LoginUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + properties.getJwt().getExpirationSeconds() * 1000L);
        return Jwts.builder()
                .setSubject(user.getUsername())
                .setIssuer(properties.getJwt().getIssuer())
                .claim("uid", user.getUserId())
                .claim("roles", user.getRoles())
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public Claims parse(String token) {
        Jws<Claims> jws = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .requireIssuer(properties.getJwt().getIssuer())
                .build()
                .parseClaimsJws(token);
        return jws.getBody();
    }

    public String getUsername(String token) {
        return parse(token).getSubject();
    }

    @SuppressWarnings("unchecked")
    public List<String> getRoles(String token) {
        Object roles = parse(token).get("roles");
        return roles instanceof List ? (List<String>) roles : null;
    }

    public long getExpirationSeconds() {
        return properties.getJwt().getExpirationSeconds();
    }
}
