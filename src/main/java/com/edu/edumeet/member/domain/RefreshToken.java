package com.edu.edumeet.member.domain;

import jakarta.persistence.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import lombok.*;

@Entity
@Table(name = "refresh_token", uniqueConstraints = @UniqueConstraint(columnNames = "member_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@Getter
public class RefreshToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "family_id", nullable = false, length = 36)
    private String familyId;

    @Column(nullable = false)
    private LocalDateTime expiration;

    // 정적 팩토리 메서드
    public static RefreshToken create(
            Long memberId, String token, String familyId, LocalDateTime expiration) {
        return RefreshToken.builder()
                .memberId(memberId)
                .tokenHash(hash(token))
                .familyId(familyId)
                .expiration(expiration)
                .build();
    }

    public static String hash(String token) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // 비즈니스 로직 메서드
    public void updateToken(String newTokenHash, String newFamilyId, LocalDateTime newExpiration) {
        this.tokenHash = newTokenHash;
        this.familyId = newFamilyId;
        this.expiration = newExpiration;
    }
}
