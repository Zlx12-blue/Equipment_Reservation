package com.lab.reservation.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class BatchApprovalRequest {

    @NotEmpty
    private List<String> taskIds;

    @NotNull
    private Boolean approved;

    private String comment;
}
