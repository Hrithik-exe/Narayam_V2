package com.narayam.security;

import com.narayam.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Blocks DNS rebinding: only loopback host names are accepted. The port is not
 * checked, so MockMvc and random-port tests work.
 */
class HostCheckFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED = Set.of("127.0.0.1", "localhost");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        if (!ALLOWED.contains(request.getServerName())) {
            SecurityConfig.writeProblem(response, ErrorCode.FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }
}
