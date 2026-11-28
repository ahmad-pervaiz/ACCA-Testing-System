package com.examledger.identity;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Clock;
import java.util.LinkedHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bounded per-instance IP limit. Use a shared edge limit when deploying multiple instances. */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {
    private record Window(long start, int count) {}
    private final LinkedHashMap<String, Window> windows = new LinkedHashMap<>();
    private final Clock clock = Clock.systemUTC();
    private synchronized boolean allow(String address) {
        long now = clock.millis();
        windows.entrySet().removeIf(e -> now - e.getValue().start() >= 900_000);
        Window old = windows.get(address);
        if (old == null && windows.size() >= 10_000) return false;
        Window next = old == null ? new Window(now, 1) : new Window(old.start(), old.count() + 1);
        windows.put(address, next); return next.count() <= 30;
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        if (request.getMethod().equals("POST") && request.getRequestURI().startsWith("/api/auth/") && !allow(request.getRemoteAddr())) {
            response.setStatus(429); response.setHeader("Retry-After", "900"); return;
        }
        chain.doFilter(request, response);
    }
}
