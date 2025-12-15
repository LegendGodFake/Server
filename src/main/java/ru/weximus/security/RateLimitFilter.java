package ru.weximus.security;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class RateLimitFilter implements Filter {

    @Autowired
    private RateLimitService rateLimitService;

    @Autowired
    private FraudDetectionService fraudDetectionService;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String clientIp = getClientIp(httpRequest);
        String endpoint = httpRequest.getRequestURI();
        String method = httpRequest.getMethod();

        String login = httpRequest.getParameter("login");

        if (!fraudDetectionService.checkRequestLimit(clientIp, login, endpoint)) {
            httpResponse.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            httpResponse.setContentType("application/json");
            httpResponse.getWriter().write("{\"error\":\"Rate limit exceeded\"}");
            return;
        }

        String rateKey = clientIp + ":" + endpoint + ":" + method;

        RateLimitService.RateLimitTier tier = getTier(endpoint, method);

        if (!rateLimitService.tryConsume(rateKey, tier)) {
            httpResponse.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            httpResponse.setContentType("application/json");
            httpResponse.getWriter().write("{\"error\":\"Too many requests\"}");
            return;
        }

        chain.doFilter(request, response);
    }

    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private RateLimitService.RateLimitTier getTier(String endpoint, String method) {
        if (endpoint.contains("/save") && "GET".equals(method)) {
            return RateLimitService.RateLimitTier.AUTH;
        }
        if (endpoint.contains("/config/save")) {
            return RateLimitService.RateLimitTier.CONFIG_SAVE;
        }
        if (endpoint.contains("/config/load")) {
            return RateLimitService.RateLimitTier.CONFIG_LOAD;
        }
        if (endpoint.contains("/config/share/create")) {
            return RateLimitService.RateLimitTier.AUTH;
        }
        if (endpoint.contains("/config/share/import")) {
            return RateLimitService.RateLimitTier.AUTH;
        }
        if (endpoint.contains("/config/share") || endpoint.contains("/config/delete")) {
            return RateLimitService.RateLimitTier.KEY_OPERATIONS;
        }
        if (endpoint.contains("/accounts/")) {
            return RateLimitService.RateLimitTier.KEY_OPERATIONS;
        }

        return RateLimitService.RateLimitTier.LIST_OPERATIONS;
    }

    @Override
    public void init(FilterConfig filterConfig) {
        System.out.println("EnhancedRateLimitFilter initialized");
    }

    @Override
    public void destroy() {
        System.out.println("EnhancedRateLimitFilter destroyed");
    }
}