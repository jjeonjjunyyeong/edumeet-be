package com.edu.edumeet.member.service;

import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OAuth2CodeService {

    private static final String KEY_PREFIX = "oauth2:code:";
    private static final Duration EXPIRATION = Duration.ofSeconds(60);

    private final RedisTemplate<String, String> redisTemplate;

    public String issue(Long memberId) {
        String code = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(KEY_PREFIX + code, memberId.toString(), EXPIRATION);
        return code;
    }

    public Long consume(String code) {
        String memberId = redisTemplate.opsForValue().getAndDelete(KEY_PREFIX + code);
        if (memberId == null) {
            throw new EduMeetException(ErrorCode.INVALID_OAUTH2_CODE);
        }
        return Long.valueOf(memberId);
    }
}
