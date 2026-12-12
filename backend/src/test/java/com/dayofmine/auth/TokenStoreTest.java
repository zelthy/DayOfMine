package com.dayofmine.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

class TokenStoreTest {
    @Test
    void memoryStoreConsumesAValidTokenOnlyOnce() {
        var store = new InMemoryTokenStore();
        store.save(7L, "active", Duration.ofMinutes(1));
        store.save(7L, "expired", Duration.ZERO);

        assertTrue(store.consume(7L, "active"));
        assertFalse(store.consume(7L, "active"));
        assertFalse(store.consume(7L, "expired"));
    }

    @Test
    void redisStoreConsumesThroughASingleDelete() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.delete("auth:refresh:7:active")).thenReturn(true, false);
        var store = new RedisTokenStore(redis);

        assertTrue(store.consume(7L, "active"));
        assertFalse(store.consume(7L, "active"));
        verify(redis, times(2)).delete("auth:refresh:7:active");
        verifyNoMoreInteractions(redis);
    }
}
