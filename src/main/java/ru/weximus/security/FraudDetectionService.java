package ru.weximus.security;

import org.springframework.stereotype.Service;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
public class FraudDetectionService {

    private final ConcurrentHashMap<String, RequestCounter> ipCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, RequestCounter> loginCounters = new ConcurrentHashMap<>();

    private static class RequestCounter {
        long count;
        long lastReset;

        RequestCounter() {
            this.count = 1;
            this.lastReset = System.currentTimeMillis();
        }

        void increment() {
            long now = System.currentTimeMillis();
            if (now - lastReset > TimeUnit.MINUTES.toMillis(1)) {
                count = 1;
                lastReset = now;
            } else {
                count++;
            }
        }

        long getCount() {
            long now = System.currentTimeMillis();
            if (now - lastReset > TimeUnit.MINUTES.toMillis(1)) {
                return 0;
            }
            return count;
        }
    }

    public boolean checkRequestLimit(String ip, String login, String endpoint) {
        RequestCounter ipCounter = ipCounters.computeIfAbsent(ip + "_" + endpoint,
                k -> new RequestCounter());
        ipCounter.increment();

        if (login != null) {
            RequestCounter loginCounter = loginCounters.computeIfAbsent(login + "_" + endpoint,
                    k -> new RequestCounter());
            loginCounter.increment();

            if (endpoint.contains("/save") && loginCounter.getCount() > 3) {
                return false;
            }

            if (endpoint.contains("/share/create") && loginCounter.getCount() > 5) {
                return false;
            }

            if (endpoint.contains("/accounts/") && loginCounter.getCount() > 20) {
                return false;
            }
        }

        if (ipCounter.getCount() > 50) {
            return false;
        }

        return true;
    }

    public void cleanup() {
        long cutoff = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(10);

        ipCounters.entrySet().removeIf(entry -> {
            RequestCounter counter = entry.getValue();
            return System.currentTimeMillis() - counter.lastReset > TimeUnit.MINUTES.toMillis(10);
        });

        loginCounters.entrySet().removeIf(entry -> {
            RequestCounter counter = entry.getValue();
            return System.currentTimeMillis() - counter.lastReset > TimeUnit.MINUTES.toMillis(10);
        });
    }
}