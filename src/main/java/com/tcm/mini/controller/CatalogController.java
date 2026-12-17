package com.tcm.mini.controller;

import com.tcm.mini.common.Result;
import com.tcm.mini.entity.Schedule;
import com.tcm.mini.entity.Therapist;
import com.tcm.mini.entity.TherapyItem;
import com.tcm.mini.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class CatalogController {

    private final CatalogService catalogService;

    @GetMapping("/items")
    public Result<List<TherapyItem>> items() {
        return Result.success(catalogService.listItems());
    }

    @GetMapping("/therapists")
    public Result<List<Therapist>> therapists() {
        return Result.success(catalogService.listTherapists());
    }

    @GetMapping("/schedules")
    public Result<List<Schedule>> schedules(
            @RequestParam(required = false) Long therapistId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.success(catalogService.listSchedules(therapistId, date));
    }
}
