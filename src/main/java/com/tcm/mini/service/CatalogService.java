package com.tcm.mini.service;

import com.tcm.mini.dto.ScheduleCreateDTO;
import com.tcm.mini.entity.Schedule;
import com.tcm.mini.entity.Therapist;
import com.tcm.mini.entity.TherapyItem;

import java.time.LocalDate;
import java.util.List;

public interface CatalogService {

    List<TherapyItem> listItems();

    List<Therapist> listTherapists();

    List<Schedule> listSchedules(Long therapistId, LocalDate date);

    Schedule createSchedule(ScheduleCreateDTO dto);
}
