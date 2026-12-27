package com.ctfprank;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

@WebFilter("/*")
public class Utf8Filter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");

        if (request instanceof HttpServletRequest httpReq && response instanceof HttpServletResponse httpResp) {
            httpResp.setHeader("X-Content-Type-Options", "nosniff");
            httpResp.setHeader("X-Frame-Options", "DENY");
            httpResp.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");

            String uri = httpReq.getRequestURI();
            String contextPath = httpReq.getContextPath();
            if (uri.startsWith(contextPath + "/api/")) {
                httpResp.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, private");
                httpResp.setHeader("Pragma", "no-cache");
            }
        }

        chain.doFilter(request, response);
    }
}
