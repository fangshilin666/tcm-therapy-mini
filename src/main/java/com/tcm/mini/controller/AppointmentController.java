package com.tcm.mini.controller;

import com.tcm.mini.common.Result;
import com.tcm.mini.dto.AppointmentCreateDTO;
import com.tcm.mini.entity.Appointment;
import com.tcm.mini.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService appointmentService;

    @PostMapping
    public Result<Appointment> create(@RequestBody @Validated AppointmentCreateDTO dto) {
        return Result.success(appointmentService.create(dto));
    }

    @GetMapping("/my")
    public Result<List<Appointment>> my(@RequestParam(required = false) String status) {
        return Result.success(appointmentService.listMine(status));
    }

    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id) {
        appointmentService.cancel(id);
        return Result.success();
    }
}
