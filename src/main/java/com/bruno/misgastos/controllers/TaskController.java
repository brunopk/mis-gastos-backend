package com.bruno.misgastos.controllers;

import com.bruno.misgastos.dto.*;
import com.bruno.misgastos.services.SpendsService;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


// TODO: when creating a spend, task should be checked in order to find the corresponding task, if it exists (with the same category, subcategory, and group) or return 409 if more than one tasks exist

// TODO: Create a PATCH ${API_URL}/tasks/{id} that only allows to set the is_google_task_completed (and set the Google Task as completed).

@RestController
@RequestMapping("/tasks")
public class TaskController {

  private final SpendsService spendsService;

  @Autowired
  public TaskController(SpendsService spendsService) {
    this.spendsService = spendsService;
  }

  @GetMapping
  public ResponseEntity<List<TaskDto>> getTasks() {
    // TODO: create an endpoint to return tasks, task JSON should contain associated task config and spend (if there's an associated spend) information
    // TODO: CONTINUE with design and tasks for notifications OpenSpec changes
    return new ResponseEntity<>(new ArrayList<>(), HttpStatus.OK);
  }

}
