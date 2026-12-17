package com.tcm.mini.service;

import com.tcm.mini.dto.AppointmentCreateDTO;
import com.tcm.mini.entity.Appointment;

import java.util.List;

public interface AppointmentService {

    Appointment create(AppointmentCreateDTO dto);

    List<Appointment> listMine(String status);

    void cancel(Long appointmentId);

    Appointment confirm(Long appointmentId);

    Appointment complete(Long appointmentId);
}
