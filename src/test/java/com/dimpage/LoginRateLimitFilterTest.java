package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;

class LoginRateLimitFilterTest {
    @Test
    void rejectsThirtyFirstAttemptAndSeparatesDestinations() throws Exception {
        var filter = new LoginRateLimitFilter();
        var passed = new AtomicInteger();
        var request = new MockHttpServletRequest("POST", "/api/login");
        request.setServletPath("/api/login");
        request.setRemoteAddr("127.0.0.1");
        for (int index=0; index<30; index++) {
            var response = new MockHttpServletResponse();
            filter.doFilterInternal(request, response, (req,res) -> passed.incrementAndGet());
            assertEquals(200, response.getStatus());
        }
        var blocked = new MockHttpServletResponse();
        filter.doFilterInternal(request, blocked, (req,res) -> passed.incrementAndGet());
        assertEquals(429, blocked.getStatus());
        assertEquals("900", blocked.getHeader("Retry-After"));
        assertEquals(30, passed.get());
        request.setServletPath("/api/auth/forgot-password");
        var independent = new MockHttpServletResponse();
        filter.doFilterInternal(request, independent, (req,res) -> passed.incrementAndGet());
        assertEquals(200, independent.getStatus());
        assertEquals(31, passed.get());
    }
}
