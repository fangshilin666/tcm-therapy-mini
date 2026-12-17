package com.tcm.mini.controller;

import com.tcm.mini.common.Result;
import com.tcm.mini.dto.LoginDTO;
import com.tcm.mini.dto.LoginVO;
import com.tcm.mini.dto.RegisterDTO;
import com.tcm.mini.entity.User;
import com.tcm.mini.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public Result<LoginVO> register(@RequestBody @Validated RegisterDTO dto) {
        return Result.success(authService.register(dto));
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody @Validated LoginDTO dto) {
        return Result.success(authService.login(dto));
    }

    @GetMapping("/me")
    public Result<User> me() {
        return Result.success(authService.currentUser());
    }
}
