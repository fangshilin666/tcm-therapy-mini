package com.tcm.mini.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@TableName("appointment")
public class Appointment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long scheduleId;

    private Long therapistId;

    private Long itemId;

    private LocalDate appointDate;

    private LocalTime startTime;

    private LocalTime endTime;

    /** PENDING-待确认 CONFIRMED-已确认 COMPLETED-已完成 CANCELLED-已取消 */
    private String status;

    private String remark;

    @TableLogic
    @JsonIgnore
    private Integer deleted;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
