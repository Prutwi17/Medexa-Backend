package com.medexa.common.web;

import jakarta.servlet.http.HttpServletRequest;

public final class ClientIpResolver {

    private ClientIpResolver() {
    }

    /**
     * Resolves the client IP from {@code HttpServletRequest.getRemoteAddr()}.
     * Proxy headers should only be honored via Spring's {@code server.forward-headers-strategy}
     * with trusted proxy configuration, never by blindly trusting arbitrary client headers.
     */
    public static String resolve(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
