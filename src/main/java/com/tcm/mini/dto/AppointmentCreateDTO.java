package com.tcm.mini.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class AppointmentCreateDTO {

    @NotNull(message = "排班ID不能为空")
    private Long scheduleId;

    @NotNull(message = "理疗项目ID不能为空")
    private Long itemId;

    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;
}
