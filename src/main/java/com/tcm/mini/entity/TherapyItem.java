package com.tcm.mini.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("therapy_item")
public class TherapyItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private Integer durationMinutes;

    private BigDecimal price;

    private String description;

    private Integer status;

    @TableLogic
    @JsonIgnore
    private Integer deleted;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
