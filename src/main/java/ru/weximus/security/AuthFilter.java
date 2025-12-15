package ru.weximus.security;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.PrintWriter;

@Component
public class AuthFilter implements Filter {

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
            String signature = httpRequest.getHeader("X-Signature");

            String data = httpRequest.getRequestURI();

            if (randomToken == null || timestampStr == null || signature == null) {
                sendError(httpResponse, "Missing authentication headers");
                return;
            }

            if (!randomToken.matches("^[a-zA-Z]{32}$")) {
                sendError(httpResponse, "Invalid token format. Expected 32 letters, got: " + randomToken);
                return;
            }

            long timestamp;
            try {
                timestamp = Long.parseLong(timestampStr);
            } catch (NumberFormatException e) {
                sendError(httpResponse, "Invalid timestamp format: " + timestampStr);
                return;
            }

            long currentTime = System.currentTimeMillis();
            long timeDiff = Math.abs(currentTime - timestamp);
            long maxTimeDiff = 60000;

            if (timeDiff > maxTimeDiff) {
                sendError(httpResponse, "Token expired. Time diff: " + timeDiff + "ms");
                return;
            }

            String expectedSignature = TokenUtil.createSignature(data, randomToken, timestamp);

            if (!expectedSignature.equals(signature)) {
                String alternativeData = data + "|" + httpRequest.getMethod();
                String alternativeSignature = TokenUtil.createSignature(alternativeData, randomToken, timestamp);

                if (alternativeSignature.equals(signature)) {
                    System.out.println("Signature verified with alternative data: " + alternativeData);
                } else {
                    sendError(httpResponse, "Invalid signature\n" +
                            "Expected: " + expectedSignature + "\n" +
                            "Received: " + signature + "\n" +
                            "Data used: " + data + "\n" +
                            "Token: " + randomToken + "\n" +
                            "Timestamp: " + timestamp);
                    return;
                }
            }
            chain.doFilter(request, response);

        } catch (Exception e) {
            System.err.println("Ошибка в фильтре аутентификации: " + e.getMessage());
            e.printStackTrace();
            sendError(httpResponse, "Authentication error: " + e.getMessage());
        }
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
        System.out.println("AuthFilter initialized");
    }

    @Override
    public void destroy() {
        System.out.println("AuthFilter destroyed");
    }
}