package com.tcm.mini.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
public class ScheduleCreateDTO {

    @NotNull(message = "理疗师ID不能为空")
    private Long therapistId;

    @NotNull(message = "排班日期不能为空")
    private LocalDate workDate;

    @NotNull(message = "开始时间不能为空")
    private LocalTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalTime endTime;
}
