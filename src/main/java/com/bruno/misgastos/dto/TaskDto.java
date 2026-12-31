package com.bruno.misgastos.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;

public record TaskDto(
    int id,
    @JsonProperty("is_google_task_completed") boolean isGoogleTaskCompleted,
    @JsonProperty("task_config") TaskConfigDto taskConfig,
    @JsonProperty("spend_id") Integer spendId,
    @JsonProperty("created_date") OffsetDateTime createdDate,
    @JsonProperty("updated_date") OffsetDateTime updatedDate,
    @JsonProperty("finished_date") OffsetDateTime finishedDate) {}
