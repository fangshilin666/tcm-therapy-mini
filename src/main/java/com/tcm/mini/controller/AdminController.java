package com.tcm.mini.controller;

import com.tcm.mini.common.Result;
import com.tcm.mini.dto.ScheduleCreateDTO;
import com.tcm.mini.entity.Appointment;
import com.tcm.mini.entity.Schedule;
import com.tcm.mini.service.AppointmentService;
import com.tcm.mini.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final CatalogService catalogService;
    private final AppointmentService appointmentService;

    @PostMapping("/schedules")
    public Result<Schedule> createSchedule(@RequestBody @Validated ScheduleCreateDTO dto) {
        return Result.success(catalogService.createSchedule(dto));
    }

    @PostMapping("/appointments/{id}/confirm")
    public Result<Appointment> confirm(@PathVariable Long id) {
        return Result.success(appointmentService.confirm(id));
    }

    @PostMapping("/appointments/{id}/complete")
    public Result<Appointment> complete(@PathVariable Long id) {
        return Result.success(appointmentService.complete(id));
    }
}
