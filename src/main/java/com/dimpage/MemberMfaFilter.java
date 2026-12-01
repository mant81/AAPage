package com.dimpage;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Clock;
import java.util.Set;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class MemberMfaFilter extends OncePerRequestFilter {
 public static final String PENDING="DIMPage.memberMfaPending";
 private final Clock clock;public MemberMfaFilter(Clock clock){this.clock=clock;}
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws IOException,ServletException{
  var session=req.getSession(false);Object pending=session==null?null:session.getAttribute(PENDING);
  if(pending instanceof Long until){
   if(until<=clock.millis()){SecurityContextHolder.clearContext();session.invalidate();if(req.getServletPath().startsWith("/api/")){res.sendError(401);return;}}
   else if(req.getServletPath().startsWith("/api/")&&!Set.of("/api/csrf","/api/mfa/challenge","/api/logout").contains(req.getServletPath())){res.setStatus(428);res.setContentType("application/json;charset=UTF-8");res.getWriter().write("{\"message\":\"2단계 인증을 완료하세요.\",\"mfaRequired\":true}");return;}
   else if(req.getServletPath().equals("/admin")){res.sendError(403);return;}
  }
  chain.doFilter(req,res);
 }
}
