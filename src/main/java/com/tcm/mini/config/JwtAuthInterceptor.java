package com.tcm.mini.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tcm.mini.common.JwtUtil;
import com.tcm.mini.common.Result;
import com.tcm.mini.common.UserContext;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = resolveToken(request);
        if (token == null) {
            writeError(response, 401, "未登录或 token 缺失");
            return false;
        }

        Claims claims;
        try {
            claims = jwtUtil.parse(token);
        } catch (Exception e) {
            writeError(response, 401, "token 无效或已过期");
            return false;
        }

        long userId = Long.parseLong(String.valueOf(claims.get("userId")));
        String phone = String.valueOf(claims.get("phone"));
        String role = String.valueOf(claims.get("role"));
        UserContext.set(new UserContext.LoginUser(userId, phone, role));
        request.setAttribute(RequestLogFilter.ATTR_USER, role.toLowerCase() + "#" + userId);

        String path = request.getServletPath();
        if (path.startsWith("/admin") && !"ADMIN".equals(role)) {
            // preHandle 返回 false 时不会触发 afterCompletion，必须手动清理 ThreadLocal
            UserContext.clear();
            writeError(response, 403, "无权限访问管理接口");
            return false;
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(jwtUtil.getHeader());
        if (header == null || !header.startsWith(jwtUtil.getPrefix() + " ")) {
            return null;
        }
        return header.substring(jwtUtil.getPrefix().length() + 1).trim();
    }

    private void writeError(HttpServletResponse response, int code, String message) throws IOException {
        // 同时设置 HTTP 状态码：前端（如小程序 request.js）靠 401 触发清 token 并跳登录页
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(code, message)));
    }
}
