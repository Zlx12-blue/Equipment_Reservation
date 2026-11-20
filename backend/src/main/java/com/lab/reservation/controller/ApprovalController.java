package com.lab.reservation.controller;

import com.lab.reservation.dto.ApiResponse;
import com.lab.reservation.dto.ApprovalRequest;
import com.lab.reservation.dto.BatchApprovalRequest;
import com.lab.reservation.service.ApprovalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/approvals")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
public class ApprovalController {

    private final ApprovalService approvalService;

    /** 教师/管理员待办:公共池 + 转交给本人的任务 */
    @GetMapping("/pending")
    public ApiResponse<List<Map<String, Object>>> pending(@AuthenticationPrincipal Long userId) {
        return ApiResponse.ok(approvalService.listPendingTasks(userId));
    }

    /** 当前审批人已处理的历史任务 */
    @GetMapping("/history")
    public ApiResponse<List<Map<String, Object>>> history(@AuthenticationPrincipal Long userId) {
        return ApiResponse.ok(approvalService.listHistory(userId));
    }

    /** 审批通过 / 驳回 */
    @PostMapping("/complete")
    public ApiResponse<Void> complete(@AuthenticationPrincipal Long userId,
                                      @Valid @RequestBody ApprovalRequest request) {
        approvalService.completeTask(request.getTaskId(), request.getApproved(),
                request.getComment(), userId);
        return ApiResponse.ok();
    }

    /** 批量审批 */
    @PostMapping("/batch")
    public ApiResponse<Map<String, Object>> batch(@AuthenticationPrincipal Long userId,
                                                   @Valid @RequestBody BatchApprovalRequest request) {
        int count = approvalService.batchComplete(request.getTaskIds(), request.getApproved(),
                request.getComment(), userId);
        return ApiResponse.ok(Map.of("count", count));
    }

    /** 转交审批给其他教师 */
    @PostMapping("/{taskId}/transfer")
    public ApiResponse<Void> transfer(@AuthenticationPrincipal Long userId,
                                      @PathVariable String taskId,
                                      @RequestBody Map<String, Long> body) {
        approvalService.transfer(taskId, userId, body.get("targetUserId"));
        return ApiResponse.ok();
    }

    /** 可转交的教师/管理员 */
    @GetMapping("/approvers")
    public ApiResponse<List<Map<String, Object>>> approvers() {
        return ApiResponse.ok(approvalService.listApprovers());
    }

    /** 申请人历史预约与信用统计(审批决策辅助) */
    @GetMapping("/applicant/{applicantId}")
    public ApiResponse<Map<String, Object>> applicant(@PathVariable Long applicantId) {
        return ApiResponse.ok(approvalService.applicantOverview(applicantId));
    }
}
