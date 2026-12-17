package com.tcm.mini.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tcm.mini.dto.ScheduleCreateDTO;
import com.tcm.mini.entity.Schedule;
import com.tcm.mini.entity.Therapist;
import com.tcm.mini.entity.TherapyItem;
import com.tcm.mini.exception.BusinessException;
import com.tcm.mini.mapper.ScheduleMapper;
import com.tcm.mini.mapper.TherapistMapper;
import com.tcm.mini.mapper.TherapyItemMapper;
import com.tcm.mini.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CatalogServiceImpl implements CatalogService {

    private final TherapyItemMapper itemMapper;
    private final TherapistMapper therapistMapper;
    private final ScheduleMapper scheduleMapper;

    @Override
    public List<TherapyItem> listItems() {
        return itemMapper.selectList(new LambdaQueryWrapper<TherapyItem>()
                .eq(TherapyItem::getStatus, 1)
                .orderByAsc(TherapyItem::getId));
    }

    @Override
    public List<Therapist> listTherapists() {
        return therapistMapper.selectList(new LambdaQueryWrapper<Therapist>()
                .eq(Therapist::getStatus, 1)
                .orderByAsc(Therapist::getId));
    }

    @Override
    public List<Schedule> listSchedules(Long therapistId, LocalDate date) {
        LambdaQueryWrapper<Schedule> wrapper = new LambdaQueryWrapper<Schedule>()
                .eq(therapistId != null, Schedule::getTherapistId, therapistId)
                .orderByAsc(Schedule::getWorkDate)
                .orderByAsc(Schedule::getStartTime);
        if (date != null) {
            wrapper.eq(Schedule::getWorkDate, date);
        } else {
            wrapper.ge(Schedule::getWorkDate, LocalDate.now());
        }
        return scheduleMapper.selectList(wrapper);
    }

    @Override
    public Schedule createSchedule(ScheduleCreateDTO dto) {
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new BusinessException(400, "结束时间必须晚于开始时间");
        }
        if (dto.getWorkDate().isBefore(LocalDate.now())) {
            throw new BusinessException(400, "不能给过去的日期排班");
        }
        Therapist therapist = therapistMapper.selectById(dto.getTherapistId());
        if (therapist == null || therapist.getStatus() == null || therapist.getStatus() != 1) {
            throw new BusinessException(404, "理疗师不存在或已停用");
        }
        Schedule schedule = new Schedule();
        schedule.setTherapistId(dto.getTherapistId());
        schedule.setWorkDate(dto.getWorkDate());
        schedule.setStartTime(dto.getStartTime());
        schedule.setEndTime(dto.getEndTime());
        schedule.setStatus("AVAILABLE");
        try {
            scheduleMapper.insert(schedule);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(409, "该理疗师当天同一时间已有排班");
        }
        return schedule;
    }
}
