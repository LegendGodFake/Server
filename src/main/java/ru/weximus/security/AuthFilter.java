package ru.weximus.security;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.PrintWriter;

@Component
public class AuthFilter implements Filter {

    private static final long MAX_TIME_DIFF = 60000;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String path = httpRequest.getRequestURI();

        if (path.equals("/") || path.equals("/health")) {
            chain.doFilter(request, response);
            return;
        }

        try {
            String randomToken = httpRequest.getHeader("X-Token");
            String timestampStr = httpRequest.getHeader("X-Timestamp");
            String nonce = httpRequest.getHeader("X-Nonce");
            String signature = httpRequest.getHeader("X-Signature");

            String method = httpRequest.getMethod();
            String data = httpRequest.getRequestURI();
            String body = getRequestBody(httpRequest);

            if (randomToken == null || timestampStr == null || nonce == null || signature == null) {
                sendError(httpResponse, "Missing authentication headers");
                return;
            }

            if (!randomToken.matches("^[a-zA-Z]{32}$")) {
                sendError(httpResponse, "Invalid token format");
                return;
            }

            long timestamp;
            try {
                timestamp = Long.parseLong(timestampStr);
            } catch (NumberFormatException e) {
                sendError(httpResponse, "Invalid timestamp format");
                return;
            }

            long currentTime = System.currentTimeMillis();
            long timeDiff = Math.abs(currentTime - timestamp);

            if (timeDiff > MAX_TIME_DIFF) {
                sendError(httpResponse, "Token expired");
                return;
            }

            String ip = getClientIp(httpRequest);
            if (isSuspiciousRequest(ip, timestamp)) {
                Thread.sleep(2000);
                sendError(httpResponse, "Suspicious activity detected");
                return;
            }

            boolean isValid = TokenUtil.verifySignature(
                    method, data, body, randomToken, timestamp, nonce, signature
            );

            if (!isValid) {
                sendError(httpResponse, "Invalid signature");
                return;
            }

            chain.doFilter(request, response);

        } catch (Exception e) {
            sendError(httpResponse, "Authentication error");
        }
    }

    private String getRequestBody(HttpServletRequest request) throws IOException {
        if (request.getContentLength() > 0 && request.getInputStream() != null) {
            byte[] bytes = request.getInputStream().readAllBytes();
            if (bytes.length > 0) {
                return new String(bytes);
            }
        }
        return null;
    }

    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private boolean isSuspiciousRequest(String ip, long timestamp) {
        return false;
    }

    private void sendError(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("text/plain");
        PrintWriter writer = response.getWriter();
        writer.write(message);
        writer.flush();
    }

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        System.out.println("EnhancedAuthFilter initialized");
    }

    @Override
    public void destroy() {
        System.out.println("EnhancedAuthFilter destroyed");
    }
}