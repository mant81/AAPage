package com.dimpage;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;

/** Bounded aggregate counts only; never retains URI, identity, query, headers or body. */
@Component
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE+10)
public class RequestMetrics extends OncePerRequestFilter {
    private long requests,serverErrors,pageSaves,pageConflicts,pageDenied,pageSaveErrors;
    private final ArrayDeque<Long> saveDurations=new ArrayDeque<>();
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException {
        long started=System.nanoTime();boolean completed=false;
        try{chain.doFilter(request,response);completed=true;}
        finally{record(request.getMethod(),request.getRequestURI(),completed?response.getStatus():500,System.nanoTime()-started);}
    }
    synchronized void record(String method,String path,int status,long nanos){
        requests++;if(status>=500)serverErrors++;
        if(method.equals("PATCH")&&path.matches("/api/pages/[^/]+")) {
            if(status>=200&&status<300){pageSaves++;if(saveDurations.size()==1000)saveDurations.removeFirst();saveDurations.addLast(Math.max(0,nanos/1_000_000));}
            else if(status==409)pageConflicts++;else if(status==401||status==403)pageDenied++;else if(status>=500)pageSaveErrors++;
        }
    }
    public synchronized Map<String,Object> snapshot(){
        var value=new LinkedHashMap<String,Object>();value.put("requests",requests);value.put("serverErrors",serverErrors);value.put("pageSaves",pageSaves);value.put("pageConflicts",pageConflicts);value.put("pageDenied",pageDenied);value.put("pageSaveErrors",pageSaveErrors);
        value.put("saveAttemptSuccessRatio",pageSaves+pageSaveErrors==0?null:(double)pageSaves/(pageSaves+pageSaveErrors));
        var sorted=new ArrayList<>(saveDurations);Collections.sort(sorted);value.put("saveResponseP95Ms",sorted.isEmpty()?null:sorted.get((int)Math.ceil(sorted.size()*.95)-1));value.put("latencySamples",sorted.size());return value;
    }
}
