package com.tcm.mini.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginVO {

    private String token;

    private Long userId;

    private String phone;

    private String nickname;

    private String role;
}
