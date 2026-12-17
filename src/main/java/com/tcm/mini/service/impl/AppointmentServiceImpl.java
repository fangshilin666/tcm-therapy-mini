package com.tcm.mini.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tcm.mini.common.UserContext;
import com.tcm.mini.dto.AppointmentCreateDTO;
import com.tcm.mini.entity.Appointment;
import com.tcm.mini.entity.Schedule;
import com.tcm.mini.entity.TherapyItem;
import com.tcm.mini.exception.BusinessException;
import com.tcm.mini.mapper.AppointmentMapper;
import com.tcm.mini.mapper.ScheduleMapper;
import com.tcm.mini.mapper.TherapyItemMapper;
import com.tcm.mini.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 预约核心逻辑：用 schedule 表的条件更新（CAS）占号，防止同一时段被重复预约。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentServiceImpl implements AppointmentService {

    private static final String SCHEDULE_AVAILABLE = "AVAILABLE";
    private static final String SCHEDULE_BOOKED = "BOOKED";

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_CANCELLED = "CANCELLED";

    private final AppointmentMapper appointmentMapper;
    private final ScheduleMapper scheduleMapper;
    private final TherapyItemMapper itemMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Appointment create(AppointmentCreateDTO dto) {
        Schedule schedule = scheduleMapper.selectById(dto.getScheduleId());
        if (schedule == null) {
            throw new BusinessException(404, "排班不存在");
        }
        if (!SCHEDULE_AVAILABLE.equals(schedule.getStatus())) {
            throw new BusinessException(409, "该时段已被预约或已停诊");
        }
        if (isExpired(schedule)) {
            throw new BusinessException(400, "该时段已过期");
        }
        TherapyItem item = itemMapper.selectById(dto.getItemId());
        if (item == null || item.getStatus() == null || item.getStatus() != 1) {
            throw new BusinessException(404, "理疗项目不存在或已下架");
        }

        // 关键：只有 status 仍为 AVAILABLE 时才能改成 BOOKED，数据库行锁保证并发下只有一个请求成功
        int updated = scheduleMapper.update(null, new LambdaUpdateWrapper<Schedule>()
                .eq(Schedule::getId, schedule.getId())
                .eq(Schedule::getStatus, SCHEDULE_AVAILABLE)
                .set(Schedule::getStatus, SCHEDULE_BOOKED));
        if (updated == 0) {
            throw new BusinessException(409, "手慢了，该时段刚被约走");
        }

        Appointment appointment = new Appointment();
        appointment.setUserId(UserContext.userId());
        appointment.setScheduleId(schedule.getId());
        appointment.setTherapistId(schedule.getTherapistId());
        appointment.setItemId(item.getId());
        appointment.setAppointDate(schedule.getWorkDate());
        appointment.setStartTime(schedule.getStartTime());
        appointment.setEndTime(schedule.getEndTime());
        appointment.setStatus(STATUS_PENDING);
        appointment.setRemark(dto.getRemark());
        appointmentMapper.insert(appointment);
        return appointment;
    }

    @Override
    public List<Appointment> listMine(String status) {
        return appointmentMapper.selectList(new LambdaQueryWrapper<Appointment>()
                .eq(Appointment::getUserId, UserContext.userId())
                .eq(status != null && !status.isBlank(), Appointment::getStatus, status)
                .orderByDesc(Appointment::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long appointmentId) {
        Appointment appointment = appointmentMapper.selectById(appointmentId);
        if (appointment == null) {
            throw new BusinessException(404, "预约不存在");
        }
        if (!appointment.getUserId().equals(UserContext.userId())) {
            throw new BusinessException(403, "无权取消他人的预约");
        }
        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, appointmentId)
                .eq(Appointment::getStatus, STATUS_PENDING)
                .set(Appointment::getStatus, STATUS_CANCELLED));
        if (updated == 0) {
            throw new BusinessException(400, "只有待确认的预约可以取消");
        }
        // 释放号源，允许其他人重新预约该时段
        scheduleMapper.update(null, new LambdaUpdateWrapper<Schedule>()
                .eq(Schedule::getId, appointment.getScheduleId())
                .eq(Schedule::getStatus, SCHEDULE_BOOKED)
                .set(Schedule::getStatus, SCHEDULE_AVAILABLE));
    }

    @Override
    public Appointment confirm(Long appointmentId) {
        return transition(appointmentId, STATUS_PENDING, STATUS_CONFIRMED, "只有待确认的预约可以确认");
    }

    @Override
    public Appointment complete(Long appointmentId) {
        return transition(appointmentId, STATUS_CONFIRMED, STATUS_COMPLETED, "只有已确认的预约可以完成");
    }

    private Appointment transition(Long appointmentId, String from, String to, String errorMessage) {
        Appointment appointment = appointmentMapper.selectById(appointmentId);
        if (appointment == null) {
            throw new BusinessException(404, "预约不存在");
        }
        int updated = appointmentMapper.update(null, new LambdaUpdateWrapper<Appointment>()
                .eq(Appointment::getId, appointmentId)
                .eq(Appointment::getStatus, from)
                .set(Appointment::getStatus, to));
        if (updated == 0) {
            throw new BusinessException(400, errorMessage);
        }
        appointment.setStatus(to);
        return appointment;
    }

    private boolean isExpired(Schedule schedule) {
        LocalDate today = LocalDate.now();
        if (schedule.getWorkDate().isBefore(today)) {
            return true;
        }
        return schedule.getWorkDate().isEqual(today) && schedule.getStartTime().isBefore(LocalTime.now());
    }
}
