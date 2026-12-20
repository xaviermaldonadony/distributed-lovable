package com.example.distributed_lovable.intelligence_service.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.function.Supplier;

/**
 * Runs an action with a given Authentication bound to the current thread.
 * <p>
 * The Feign RequestInterceptor in common-lib forwards the JWT from the thread-local
 * SecurityContextHolder. Code running on Reactor worker threads (Spring AI advisors
 * and tool calls during streaming) has no SecurityContext, so downstream calls would
 * be sent without a token and rejected with 403.
 */
public final class SecurityContextRunner {

    private SecurityContextRunner() {
    }

    public static <T> T callAs(Authentication authentication, Supplier<T> action) {
        if (authentication == null) {
            return action.get();
        }

        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
}
