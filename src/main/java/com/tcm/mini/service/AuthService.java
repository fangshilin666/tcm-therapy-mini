package com.tcm.mini.service;

import com.tcm.mini.dto.LoginDTO;
import com.tcm.mini.dto.LoginVO;
import com.tcm.mini.dto.RegisterDTO;
import com.tcm.mini.entity.User;

public interface AuthService {

    LoginVO register(RegisterDTO dto);

    LoginVO login(LoginDTO dto);

    User currentUser();
}
