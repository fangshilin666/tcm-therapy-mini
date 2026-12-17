package com.tcm.mini;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.tcm.mini.mapper")
public class TcmMiniApplication {

    public static void main(String[] args) {
        SpringApplication.run(TcmMiniApplication.class, args);
    }
}
