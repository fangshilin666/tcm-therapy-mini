package com.tcm.mini.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.tcm.mini.common.UserContext;
import com.tcm.mini.dto.AppointmentCreateDTO;
import com.tcm.mini.entity.Appointment;
import com.tcm.mini.entity.Schedule;
import com.tcm.mini.entity.TherapyItem;
import com.tcm.mini.exception.BusinessException;
import com.tcm.mini.mapper.AppointmentMapper;
import com.tcm.mini.mapper.ScheduleMapper;
import com.tcm.mini.mapper.TherapyItemMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AppointmentServiceImpl 单元测试：不依赖 MySQL，Mapper 用 Mockito 模拟。
 * 覆盖 5 个核心场景：成功预约 / 409 冲突 / 400 过期 / 403 越权 / 取消释放号源。
 */
@ExtendWith(MockitoExtension.class)
class AppointmentServiceImplTest {

    @Mock
    private AppointmentMapper appointmentMapper;

    @Mock
    private ScheduleMapper scheduleMapper;

    @Mock
    private TherapyItemMapper itemMapper;

    @InjectMocks
    private AppointmentServiceImpl service;

    @BeforeAll
    static void initLambdaCache() {
        // LambdaUpdateWrapper 的 eq(Schedule::getId, ...) 需要 MyBatis-Plus 的实体元数据缓存，
        // 纯单元测试没有启动 Spring 容器，需要手动初始化一次
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Schedule.class);
        TableInfoHelper.initTableInfo(assistant, Appointment.class);
    }

    @BeforeEach
    void setUp() {
        // 模拟已登录用户：userId = 100L
        UserContext.set(new UserContext.LoginUser(100L, "13900000000", "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("成功预约：CAS 占号成功后写入 PENDING 预约单，且顺序为先占号再落单")
    void create_success() {
        // given
        Schedule schedule = availableSchedule();
        TherapyItem item = onShelfItem();
        when(scheduleMapper.selectById(10L)).thenReturn(schedule);
        when(itemMapper.selectById(1L)).thenReturn(item);
        when(scheduleMapper.update(any(), any())).thenReturn(1); // CAS 占号成功
        when(appointmentMapper.insert(any(Appointment.class))).thenReturn(1);

        // when
        Appointment result = service.create(createDTO());

        // then
        assertThat(result).isNotNull();
        assertThat(result.getUserId()).isEqualTo(100L);
        assertThat(result.getScheduleId()).isEqualTo(10L);
        assertThat(result.getTherapistId()).isEqualTo(3L);
        assertThat(result.getItemId()).isEqualTo(1L);
        assertThat(result.getAppointDate()).isEqualTo(schedule.getWorkDate());
        assertThat(result.getStartTime()).isEqualTo(schedule.getStartTime());
        assertThat(result.getEndTime()).isEqualTo(schedule.getEndTime());
        assertThat(result.getStatus()).isEqualTo("PENDING");
        assertThat(result.getRemark()).isEqualTo("肩颈不适");

        InOrder inOrder = inOrder(scheduleMapper, appointmentMapper);
        inOrder.verify(scheduleMapper).update(any(), any());              // 先占号
        inOrder.verify(appointmentMapper).insert(any(Appointment.class)); // 再落单
    }

    @Test
    @DisplayName("并发冲突：CAS 影响行数为 0 时返回 409，且不会写入预约单")
    void create_conflict_shouldThrow409() {
        // given：SELECT 时还是 AVAILABLE，但 CAS 更新时被其他请求抢先改掉了
        when(scheduleMapper.selectById(10L)).thenReturn(availableSchedule());
        when(itemMapper.selectById(1L)).thenReturn(onShelfItem());
        when(scheduleMapper.update(any(), any())).thenReturn(0); // CAS 失败

        // when
        BusinessException ex = catchThrowableOfType(() -> service.create(createDTO()), BusinessException.class);

        // then
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo(409);
        assertThat(ex.getMessage()).contains("刚被约走");
        verify(appointmentMapper, never()).insert(any(Appointment.class));
    }

    @Test
    @DisplayName("时段过期：400，且不会尝试占号")
    void create_expired_shouldThrow400() {
        // given：号源日期是昨天
        Schedule schedule = availableSchedule();
        schedule.setWorkDate(LocalDate.now().minusDays(1));
        when(scheduleMapper.selectById(10L)).thenReturn(schedule);

        // when
        BusinessException ex = catchThrowableOfType(() -> service.create(createDTO()), BusinessException.class);

        // then
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex.getMessage()).contains("已过期");
        verify(scheduleMapper, never()).update(any(), any());
        verify(appointmentMapper, never()).insert(any(Appointment.class));
    }

    @Test
    @DisplayName("越权取消：取消他人预约返回 403，且不修改任何数据")
    void cancel_othersAppointment_shouldThrow403() {
        // given：预约单属于用户 200L，当前登录用户是 100L
        Appointment appointment = pendingAppointment();
        appointment.setUserId(200L);
        when(appointmentMapper.selectById(1L)).thenReturn(appointment);

        // when
        BusinessException ex = catchThrowableOfType(() -> service.cancel(1L), BusinessException.class);

        // then
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo(403);
        verify(appointmentMapper, never()).update(any(), any());
        verify(scheduleMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("取消待确认预约：预约置为 CANCELLED，并在同一事务内释放号源为 AVAILABLE")
    void cancel_pending_shouldCancelAndReleaseSchedule() {
        // given
        Appointment appointment = pendingAppointment();
        when(appointmentMapper.selectById(1L)).thenReturn(appointment);
        when(appointmentMapper.update(any(), any())).thenReturn(1); // 状态 CAS 成功
        when(scheduleMapper.update(any(), any())).thenReturn(1);    // 释放号源成功

        // when
        service.cancel(1L);

        // then：先改预约单状态，再释放号源
        InOrder inOrder = inOrder(appointmentMapper, scheduleMapper);
        inOrder.verify(appointmentMapper).update(any(), any());
        inOrder.verify(scheduleMapper).update(any(), any());
    }

    // ---------------- 测试数据构造 ----------------

    private Schedule availableSchedule() {
        Schedule schedule = new Schedule();
        schedule.setId(10L);
        schedule.setTherapistId(3L);
        schedule.setWorkDate(LocalDate.now().plusDays(1));
        schedule.setStartTime(LocalTime.of(9, 0));
        schedule.setEndTime(LocalTime.of(10, 0));
        schedule.setStatus("AVAILABLE");
        return schedule;
    }

    private TherapyItem onShelfItem() {
        TherapyItem item = new TherapyItem();
        item.setId(1L);
        item.setName("中医推拿");
        item.setStatus(1);
        return item;
    }

    private Appointment pendingAppointment() {
        Appointment appointment = new Appointment();
        appointment.setId(1L);
        appointment.setUserId(100L);
        appointment.setScheduleId(10L);
        appointment.setStatus("PENDING");
        return appointment;
    }

    private AppointmentCreateDTO createDTO() {
        AppointmentCreateDTO dto = new AppointmentCreateDTO();
        dto.setScheduleId(10L);
        dto.setItemId(1L);
        dto.setRemark("肩颈不适");
        return dto;
    }
}
