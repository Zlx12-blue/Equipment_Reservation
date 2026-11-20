package com.lab.reservation.service;

import com.lab.reservation.entity.Reservation;
import com.lab.reservation.entity.User;
import com.lab.reservation.repository.ReservationRepository;
import com.lab.reservation.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.HistoryService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final TaskService taskService;
    private final HistoryService historyService;
    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    /**
     * 待办任务:未认领的组任务 + 转交给我的任务。
     * 已被其他教师认领的任务不再出现在公共池中。
     */
    public List<Map<String, Object>> listPendingTasks(Long operatorId) {
        String uid = String.valueOf(operatorId);
        Map<String, Task> merged = new LinkedHashMap<>();
        taskService.createTaskQuery().taskCandidateGroup("teachers").taskUnassigned().list()
                .forEach(t -> merged.put(t.getId(), t));
        taskService.createTaskQuery().taskAssignee(uid).list()
                .forEach(t -> merged.put(t.getId(), t));
        return merged.values().stream()
                .sorted(Comparator.comparing(Task::getCreateTime).reversed())
                .map(this::toView)
                .collect(Collectors.toList());
    }

    /** 当前审批人已处理的历史任务 */
    public List<Map<String, Object>> listHistory(Long operatorId) {
        List<HistoricTaskInstance> tasks = historyService.createHistoricTaskInstanceQuery()
                .taskAssignee(String.valueOf(operatorId))
                .finished()
                .orderByHistoricTaskInstanceEndTime().desc()
                .list();
        return tasks.stream()
                .map(this::toHistoryView)
                .filter(m -> m != null)
                .collect(Collectors.toList());
    }

    /** 完成审批任务,approved 作为流程变量驱动网关走向通过/驳回分支 */
    public void completeTask(String taskId, boolean approved, String comment, Long operatorId) {
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null) {
            throw new IllegalArgumentException("任务不存在或已被处理");
        }
        if (task.getAssignee() != null && !task.getAssignee().equals(String.valueOf(operatorId))) {
            throw new IllegalStateException("该任务已由其他教师处理");
        }
        taskService.claim(taskId, String.valueOf(operatorId));
        String operatorName = userRepository.findById(operatorId)
                .map(u -> u.getRealName()).orElse("未知");
        taskService.complete(taskId, Map.of(
                "approved", approved,
                "comment", comment == null ? "" : comment,
                "operatorId", operatorId,
                "operatorName", operatorName));
    }

    /** 批量审批 */
    @Transactional
    public int batchComplete(List<String> taskIds, boolean approved, String comment, Long operatorId) {
        if (taskIds == null || taskIds.isEmpty()) {
            throw new IllegalArgumentException("请选择需要审批的任务");
        }
        int count = 0;
        for (String taskId : taskIds) {
            completeTask(taskId, approved, comment, operatorId);
            count++;
        }
        return count;
    }

    /** 将待办转交给其他教师 */
    public void transfer(String taskId, Long operatorId, Long targetUserId) {
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null) {
            throw new IllegalArgumentException("任务不存在或已被处理");
        }
        if (task.getAssignee() != null && !task.getAssignee().equals(String.valueOf(operatorId))) {
            throw new IllegalStateException("该任务已由其他教师处理");
        }
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("目标教师不存在"));
        if (target.getRole() == User.Role.STUDENT) {
            throw new IllegalArgumentException("只能转交给教师或管理员");
        }
        if (!target.isEnabled()) {
            throw new IllegalArgumentException("目标教师账号已被禁用");
        }
        if (targetUserId.equals(operatorId)) {
            throw new IllegalArgumentException("不能转交给自己");
        }
        taskService.claim(taskId, String.valueOf(operatorId));
        taskService.setAssignee(taskId, String.valueOf(targetUserId));
        notificationService.notifyUser(targetUserId, "TRANSFER",
                "有一笔预约审批已转交给您处理");
    }

    /** 可转交的教师/管理员列表 */
    public List<Map<String, Object>> listApprovers() {
        return userRepository.findByRoleIn(List.of(User.Role.TEACHER, User.Role.ADMIN)).stream()
                .filter(User::isEnabled)
                .map(u -> {
                    Map<String, Object> view = new LinkedHashMap<>();
                    view.put("id", u.getId());
                    view.put("realName", u.getRealName());
                    view.put("username", u.getUsername());
                    view.put("role", u.getRole().name());
                    return view;
                })
                .collect(Collectors.toList());
    }

    /** 审批决策辅助:申请人的历史预约与信用统计 */
    public Map<String, Object> applicantOverview(Long applicantId) {
        User user = userRepository.findById(applicantId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        List<Reservation> all = reservationRepository.findByApplicantIdOrderByCreatedAtDesc(applicantId);
        Map<String, Long> byStatus = all.stream()
                .collect(Collectors.groupingBy(r -> r.getStatus().name(), Collectors.counting()));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", all.size());
        stats.put("approved", byStatus.getOrDefault("APPROVED", 0L));
        stats.put("pending", byStatus.getOrDefault("PENDING", 0L));
        stats.put("rejected", byStatus.getOrDefault("REJECTED", 0L));
        stats.put("cancelled", byStatus.getOrDefault("CANCELLED", 0L));

        List<Map<String, Object>> history = new ArrayList<>();
        for (Reservation r : all) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", r.getId());
            item.put("deviceName", r.getDevice().getName());
            item.put("startTime", r.getStartTime().toString());
            item.put("endTime", r.getEndTime().toString());
            item.put("purpose", r.getPurpose());
            item.put("status", r.getStatus().name());
            item.put("approverName", r.getApproverName());
            item.put("approvalComment", r.getApprovalComment());
            history.add(item);
        }

        Map<String, Object> view = new LinkedHashMap<>();
        view.put("applicantId", user.getId());
        view.put("applicantName", user.getRealName());
        view.put("username", user.getUsername());
        view.put("stats", stats);
        view.put("history", history);
        return view;
    }

    private Map<String, Object> toView(Task task) {
        Map<String, Object> vars = taskService.getVariables(task.getId());
        Object reservationId = vars.get("reservationId");
        Reservation reservation = reservationId == null ? null : reservationRepository
                .findById(Long.valueOf(reservationId.toString())).orElse(null);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("taskId", task.getId());
        view.put("taskName", task.getName());
        view.put("createTime", LocalDateTime.ofInstant(
                task.getCreateTime().toInstant(), ZoneId.systemDefault()).toString());
        view.put("reservationId", reservationId == null ? "" : reservationId);
        view.put("applicantId", reservation == null ? null : reservation.getApplicant().getId());
        view.put("applicantName", vars.getOrDefault("applicantName", ""));
        view.put("deviceName", vars.getOrDefault("deviceName", ""));
        view.put("purpose", reservation == null || reservation.getPurpose() == null ? "" : reservation.getPurpose());
        view.put("deviceId", reservation == null ? null : reservation.getDevice().getId());
        view.put("startTime", reservation == null ? null : reservation.getStartTime().toString());
        view.put("endTime", reservation == null ? null : reservation.getEndTime().toString());
        view.put("status", reservation == null ? "" : reservation.getStatus().name());
        view.put("assignee", task.getAssignee() == null ? "" : task.getAssignee());
        return view;
    }

    private Map<String, Object> toHistoryView(HistoricTaskInstance task) {
        Reservation r = reservationRepository.findByProcessInstanceId(task.getProcessInstanceId()).orElse(null);
        if (r == null) {
            return null;
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("reservationId", r.getId());
        view.put("applicantName", r.getApplicant().getRealName());
        view.put("deviceName", r.getDevice().getName());
        view.put("startTime", r.getStartTime().toString());
        view.put("endTime", r.getEndTime().toString());
        view.put("purpose", r.getPurpose());
        view.put("status", r.getStatus().name());
        view.put("approvalComment", r.getApprovalComment());
        view.put("approverName", r.getApproverName());
        view.put("finishedAt", task.getEndTime() == null ? "" : LocalDateTime.ofInstant(
                task.getEndTime().toInstant(), ZoneId.systemDefault()).toString());
        return view;
    }
}
