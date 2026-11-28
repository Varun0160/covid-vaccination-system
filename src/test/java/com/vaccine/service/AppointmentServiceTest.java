package com.vaccine.service;

import com.vaccine.dto.StatusResponse;
import com.vaccine.entity.Appointment;
import com.vaccine.entity.User;
import com.vaccine.enums.*;
import com.vaccine.exception.BusinessRuleException;
import com.vaccine.exception.ResourceNotFoundException;
import com.vaccine.repository.AppointmentRepository;
import com.vaccine.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AppointmentServiceTest {

    private static final Long USER_ID = 1L;

    @Mock AppointmentRepository appointmentRepo;
    @Mock UserRepository userRepo;
    @InjectMocks AppointmentService service;

    private final LocalDate tomorrow = LocalDate.now().plusDays(1);
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(USER_ID);
        user.setName("Test User");
        user.setRole(Role.USER);

        when(userRepo.findById(USER_ID)).thenReturn(Optional.of(user));
        // save() simply returns whatever it was given
        when(appointmentRepo.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** Pretend the database already holds this appointment state for our user. */
    private void existing(VaccineType type, AppointmentStatus status) {
        when(appointmentRepo.existsByUserIdAndVaccineTypeAndStatus(USER_ID, type, status))
                .thenReturn(true);
    }

    // ---------------- booking: allowed ----------------

    @Test
    void bookA_whenNothingDone_succeeds() {
        Appointment result = service.book(USER_ID, VaccineType.A, tomorrow);

        assertThat(result.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
        assertThat(result.getVaccineType()).isEqualTo(VaccineType.A);
        assertThat(result.getAppointmentDate()).isEqualTo(tomorrow);
        assertThat(result.getUser()).isSameAs(user);
    }

    @Test
    void bookB_whenAIsCompleted_succeeds() {
        existing(VaccineType.A, AppointmentStatus.COMPLETED);

        Appointment result = service.book(USER_ID, VaccineType.B, tomorrow);

        assertThat(result.getVaccineType()).isEqualTo(VaccineType.B);
        assertThat(result.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
    }

    @Test
    void bookToday_isAllowed() {
        Appointment result = service.book(USER_ID, VaccineType.A, LocalDate.now());
        assertThat(result.getAppointmentDate()).isEqualTo(LocalDate.now());
    }

    // ---------------- booking: rejected ----------------

    @Test
    void bookB_withoutA_isRejected() {
        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.B, tomorrow))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Complete Vaccine A");
        verify(appointmentRepo, never()).save(any());
    }

    @Test
    void bookB_whenAIsOnlyBooked_isRejected() {
        existing(VaccineType.A, AppointmentStatus.BOOKED);   // booked, NOT completed

        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.B, tomorrow))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Complete Vaccine A");
    }

    @Test
    void bookA_whenAlreadyCompleted_isRejected() {
        existing(VaccineType.A, AppointmentStatus.COMPLETED);

        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.A, tomorrow))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already completed");
        verify(appointmentRepo, never()).save(any());
    }

    @Test
    void bookA_whenAlreadyBooked_isRejected() {
        existing(VaccineType.A, AppointmentStatus.BOOKED);

        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.A, tomorrow))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already booked");
    }

    @Test
    void bookB_whenBAlreadyBooked_isRejected() {
        existing(VaccineType.A, AppointmentStatus.COMPLETED);
        existing(VaccineType.B, AppointmentStatus.BOOKED);

        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.B, tomorrow))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already booked");
    }

    @Test
    void book_withPastDate_isRejected() {
        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.A, LocalDate.now().minusDays(1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("past");
        verify(appointmentRepo, never()).save(any());
    }

    @Test
    void book_withNullDate_isRejected() {
        assertThatThrownBy(() -> service.book(USER_ID, VaccineType.A, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void book_forUnknownUser_throwsNotFound() {
        assertThatThrownBy(() -> service.book(99L, VaccineType.A, tomorrow))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------- admin: mark completed ----------------

    private Appointment bookedAppointment(VaccineType type) {
        Appointment ap = new Appointment();
        ap.setId(10L);
        ap.setUser(user);
        ap.setVaccineType(type);
        ap.setStatus(AppointmentStatus.BOOKED);
        ap.setAppointmentDate(tomorrow);
        when(appointmentRepo.findById(10L)).thenReturn(Optional.of(ap));
        return ap;
    }

    @Test
    void markCompleted_setsStatusDateAndCertificateNumber() {
        bookedAppointment(VaccineType.A);

        Appointment result = service.markCompleted(10L);

        assertThat(result.getStatus()).isEqualTo(AppointmentStatus.COMPLETED);
        assertThat(result.getCompletedDate()).isEqualTo(LocalDate.now());
        assertThat(result.getCertificateNumber()).startsWith("CERT-A-1-");
    }

    @Test
    void markCompleted_twice_isRejected() {
        Appointment ap = bookedAppointment(VaccineType.A);
        ap.setStatus(AppointmentStatus.COMPLETED);   // already done

        assertThatThrownBy(() -> service.markCompleted(10L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only a BOOKED");
    }

    @Test
    void markCompleted_unknownAppointment_throwsNotFound() {
        assertThatThrownBy(() -> service.markCompleted(9999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------- status calculation: your three user types ----------------

    @Test
    void status_user3_nothingDone() {                       // like Arun
        StatusResponse s = service.getStatus(USER_ID);

        assertThat(s.vaccineA()).isEqualTo(VaccineStatus.PENDING);
        assertThat(s.vaccineB()).isEqualTo(VaccineStatus.LOCKED);
        assertThat(s.overall()).isEqualTo(OverallStatus.NOT_VACCINATED);
        assertThat(s.canDownloadA()).isFalse();
        assertThat(s.canDownloadB()).isFalse();
    }

    @Test
    void status_user2_onlyACompleted() {                    // like Sita
        existing(VaccineType.A, AppointmentStatus.COMPLETED);

        StatusResponse s = service.getStatus(USER_ID);

        assertThat(s.vaccineA()).isEqualTo(VaccineStatus.COMPLETED);
        assertThat(s.vaccineB()).isEqualTo(VaccineStatus.PENDING);
        assertThat(s.overall()).isEqualTo(OverallStatus.PARTIALLY_VACCINATED);
        assertThat(s.canDownloadA()).isTrue();
        assertThat(s.canDownloadB()).isFalse();
    }

    @Test
    void status_user1_bothCompleted() {                     // like Ravi
        existing(VaccineType.A, AppointmentStatus.COMPLETED);
        existing(VaccineType.B, AppointmentStatus.COMPLETED);

        StatusResponse s = service.getStatus(USER_ID);

        assertThat(s.overall()).isEqualTo(OverallStatus.FULLY_VACCINATED);
        assertThat(s.canDownloadA()).isTrue();
        assertThat(s.canDownloadB()).isTrue();
    }

    @Test
    void status_aBooked_keepsBLocked_andNoDownload() {
        existing(VaccineType.A, AppointmentStatus.BOOKED);

        StatusResponse s = service.getStatus(USER_ID);

        assertThat(s.vaccineA()).isEqualTo(VaccineStatus.BOOKED);
        assertThat(s.vaccineB()).isEqualTo(VaccineStatus.LOCKED);
        assertThat(s.canDownloadA()).isFalse();
    }

    @Test
    void status_bBooked_stillNoCertificateForB() {
        existing(VaccineType.A, AppointmentStatus.COMPLETED);
        existing(VaccineType.B, AppointmentStatus.BOOKED);

        StatusResponse s = service.getStatus(USER_ID);

        assertThat(s.vaccineB()).isEqualTo(VaccineStatus.BOOKED);
        assertThat(s.canDownloadB()).isFalse();
        assertThat(s.overall()).isEqualTo(OverallStatus.PARTIALLY_VACCINATED);
    }

    @Test
    void status_forUnknownUser_throwsNotFound() {
        assertThatThrownBy(() -> service.getStatus(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}