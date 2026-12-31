package com.bruno.misgastos.dto;

import com.bruno.misgastos.enums.TaskType;
import com.fasterxml.jackson.annotation.JsonProperty;

public record TaskConfigDto(
    int id,
    @JsonProperty("task_name") String taskName,
    @JsonProperty("task_type") TaskType taskType,
    @JsonProperty("create_google_task") boolean createGoogleTask,
    @JsonProperty("category_id") int categoryId,
    @JsonProperty("subcategory_id") Integer subcategoryId,
    @JsonProperty("group_id") Integer groupId,
    @JsonProperty("account_id") int accountId,
    @JsonProperty("spend_value") double spend_value,
    @JsonProperty("spend_description") String spendDescription) {}
