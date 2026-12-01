package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
class MemberMfaFilterTest {
 final Clock clock=Clock.fixed(Instant.parse("2026-11-30T00:00:00Z"),ZoneOffset.UTC);
 @Test void pendingLoginBlocksPersonalSharedAndAdminApisButAllowsChallengeAndCsrf()throws Exception{
  for(String path:new String[]{"/api/me","/api/workspace","/api/admin/auth","/api/shares","/api/attachments/file"}){var req=new MockHttpServletRequest();req.setServletPath(path);req.getSession().setAttribute(MemberMfaFilter.PENDING,clock.millis()+600000);var res=new MockHttpServletResponse();var reached=new AtomicBoolean();new MemberMfaFilter(clock).doFilter(req,res,(a,b)->reached.set(true));assertEquals(428,res.getStatus(),path);assertFalse(reached.get());}
  for(String path:new String[]{"/api/csrf","/api/mfa/challenge","/api/logout","/"}){var req=new MockHttpServletRequest();req.setServletPath(path);req.getSession().setAttribute(MemberMfaFilter.PENDING,clock.millis()+600000);var reached=new AtomicBoolean();new MemberMfaFilter(clock).doFilter(req,new MockHttpServletResponse(),(a,b)->reached.set(true));assertTrue(reached.get());}
 }
 @Test void expiredPendingLoginInvalidatesSessionInsteadOfReleasingIt()throws Exception{var req=new MockHttpServletRequest();req.setServletPath("/api/me");var session=(MockHttpSession)req.getSession();session.setAttribute(MemberMfaFilter.PENDING,clock.millis());var res=new MockHttpServletResponse();var reached=new AtomicBoolean();new MemberMfaFilter(clock).doFilter(req,res,(a,b)->reached.set(true));assertEquals(401,res.getStatus());assertTrue(session.isInvalid());assertFalse(reached.get());}
}
