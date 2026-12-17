package com.tcm.mini.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 把每次接口调用压缩成一行日志，方便在控制台追踪"我点了什么、结果如何"。
 * 业务异常时 HTTP 状态码仍是 200，所以这里以响应体里的 code 为准。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RequestLogFilter extends OncePerRequestFilter {

    /** 登录用户信息由 JwtAuthInterceptor 写入，供本过滤器读取 */
    public static final String ATTR_USER = "trace.loginUser";

    private static final int MAX_PARAM_LENGTH = 150;
    private static final int MAX_BODY_LENGTH = 20000;

    private final ObjectMapper objectMapper;
    private final AtomicInteger seq = new AtomicInteger();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.isEmpty() || path.equals("/") || path.equals("/error")
                || path.startsWith("/assets")
                || path.endsWith(".html") || path.endsWith(".ico")
                || path.endsWith(".css") || path.endsWith(".js");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        int no = seq.incrementAndGet();
        long start = System.currentTimeMillis();

        ContentCachingRequestWrapper req = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper res = new ContentCachingResponseWrapper(response);

        try {
            chain.doFilter(req, res);
        } finally {
            long cost = System.currentTimeMillis() - start;
            try {
                log.info(buildLine(no, req, res, cost));
            } finally {
                res.copyBodyToResponse();
            }
        }
    }

    private String buildLine(int no, ContentCachingRequestWrapper req, ContentCachingResponseWrapper res, long cost) {
        String requestBody = new String(req.getContentAsByteArray(), StandardCharsets.UTF_8);
        String params = requestBody.isEmpty() ? nullToEmpty(req.getQueryString()) : requestBody;
        params = maskSensitive(params).replaceAll("\\s+", " ").trim();
        if (params.length() > MAX_PARAM_LENGTH) {
            params = params.substring(0, MAX_PARAM_LENGTH) + "…";
        }

        Object user = req.getAttribute(ATTR_USER);
        String userText = user == null ? "未登录" : user.toString();

        String responseBody = new String(res.getContentAsByteArray(), StandardCharsets.UTF_8);
        int code = res.getStatus();
        String message = "";
        try {
            if (!responseBody.isEmpty() && responseBody.length() <= MAX_BODY_LENGTH) {
                JsonNode node = objectMapper.readTree(responseBody);
                if (node.has("code")) {
                    code = node.get("code").asInt(code);
                }
                if (node.has("message")) {
                    message = node.get("message").asText("");
                }
            }
        } catch (Exception ignored) {
            // 非 JSON 响应直接沿用 HTTP 状态码
        }

        boolean ok = code == 200;
        String result = ok ? "200" : code + (message.isEmpty() ? "" : " " + message);

        return String.format("[%03d] %-6s %-26s %-9s %s %-20s %4dms  %s",
                no % 1000,
                req.getMethod(),
                abbreviate(req.getServletPath(), 26),
                abbreviate(userText, 9),
                ok ? "√" : "×",
                result,
                cost,
                params);
    }

    /** 日志里不能出现明文密码 */
    private static String maskSensitive(String text) {
        return text.replaceAll("(\"(?:password|passwordHash|oldPassword|newPassword)\"\\s*:\\s*\")[^\"]*(\")", "$1***$2");
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private static String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
