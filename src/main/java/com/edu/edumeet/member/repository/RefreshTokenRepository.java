package com.edu.edumeet.member.repository;

import com.edu.edumeet.member.domain.RefreshToken;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByMemberId(Long memberId);

    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);

    boolean existsByMemberId(Long memberId);

    @Modifying
    @Query(
            "UPDATE RefreshToken r SET r.tokenHash = :newHash, r.expiration = :expiration"
                    + " WHERE r.memberId = :memberId AND r.tokenHash = :oldHash")
    int rotate(
            @Param("memberId") Long memberId,
            @Param("oldHash") String oldHash,
            @Param("newHash") String newHash,
            @Param("expiration") LocalDateTime expiration);

    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.memberId = :memberId AND r.familyId = :familyId")
    void deleteByMemberIdAndFamilyId(
            @Param("memberId") Long memberId, @Param("familyId") String familyId);
}
