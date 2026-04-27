package com.ratelimiting.rate_limiting.filter;

import com.ratelimiting.rate_limiting.Service.RateLimitingService;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitingService rateLimitingService;

    public RateLimitFilter(RateLimitingService rateLimitingService) {
        this.rateLimitingService = rateLimitingService;
    }


    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String clientIp = getClientIp(request);
        Bucket tokenBucket = rateLimitingService.resolveBucket(clientIp);
        var probe = tokenBucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            response.addHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
            filterChain.doFilter(request, response);
        } else {
            var waitforRefill = probe.getNanosToWaitForRefill() / 1_000_000_000;
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.addHeader("X-Rate-Limit-Remaining", String.valueOf(waitforRefill));
            response.setContentType("application/json");

            String jsonRespnse = """
                    {
                    "status": %s,
                    "error": "Too many requests. Please try again after %s seconds."
                    }
                    """.formatted(HttpStatus.TOO_MANY_REQUESTS.value(), waitforRefill);
            response.getWriter().write(jsonRespnse);
        }
    }

    private String getClientIp(HttpServletRequest request){
            String xfHeader = request.getHeader("X-Forwarded-For");
            if (xfHeader == null || xfHeader.isEmpty()) {
                return request.getRemoteAddr();
            }
            return xfHeader.split(",")[0];
        }
}
