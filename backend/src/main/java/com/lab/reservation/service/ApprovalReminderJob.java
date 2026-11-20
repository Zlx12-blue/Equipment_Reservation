package com.lab.reservation.service;

import com.lab.reservation.entity.Reservation;
import com.lab.reservation.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 超时未审批提醒:每天 9 点扫描超过 24 小时仍待审批的预约,
 * 向全体教师/管理员推送提醒,避免申请长期积压。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApprovalReminderJob {

    private final ReservationRepository reservationRepository;
    private final NotificationService notificationService;

    @Scheduled(cron = "0 0 9 * * *")
    public void remindOverdue() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(24);
        List<Reservation> overdue = reservationRepository
                .findByStatusAndCreatedAtBefore(Reservation.Status.PENDING, cutoff);
        overdue.forEach(r -> notificationService.notifyAllApprovers(
                "超时提醒:" + r.getApplicant().getRealName() + " 的「" + r.getDevice().getName()
                        + "」预约(" + r.getStartTime() + " ~ " + r.getEndTime()
                        + ")已超过 24 小时未审批,请及时处理"));
        if (!overdue.isEmpty()) {
            log.info("已发送 {} 条超时审批提醒", overdue.size());
        }
    }
}
