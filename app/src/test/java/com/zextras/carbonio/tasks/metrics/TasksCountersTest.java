// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.metrics;

import com.zextras.carbonio.tasks.dal.dao.Priority;
import com.zextras.carbonio.tasks.dal.dao.Status;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class TasksCountersTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final TasksCounters counters = new TasksCounters(registry);

  @Test
  void everySeriesExistsAtZeroFromStartup() {
    Assertions.assertThat(registry.find(TasksCounters.CREATIONS).counters()).hasSize(6);
    Assertions.assertThat(registry.find(TasksCounters.STATUS_CHANGES).counters()).hasSize(4);
    Assertions.assertThat(registry.find(TasksCounters.CREATIONS).counters())
        .allSatisfy(c -> Assertions.assertThat(c.count()).isZero());
  }

  @Test
  void creationIsCountedByPriorityAndReminder() {
    counters.onCreation(new TasksCounters.TaskCreation(Priority.HIGH, true));
    counters.onCreation(new TasksCounters.TaskCreation(Priority.HIGH, true));
    counters.onCreation(new TasksCounters.TaskCreation(Priority.LOW, false));

    Assertions.assertThat(creations("high", "true")).isEqualTo(2);
    Assertions.assertThat(creations("low", "false")).isEqualTo(1);
    Assertions.assertThat(creations("high", "false")).isZero();
  }

  @Test
  void onlyReachableStatusChangesAreCounted() {
    counters.onStatusChange(new TasksCounters.TaskStatusChange(Status.OPEN, Status.COMPLETE));
    counters.onStatusChange(new TasksCounters.TaskStatusChange(Status.TRASH, Status.OPEN));
    counters.onStatusChange(new TasksCounters.TaskStatusChange(Status.OPEN, Status.OPEN));

    Assertions.assertThat(changes("open", "complete")).isEqualTo(1);
    Assertions.assertThat(registry.find(TasksCounters.STATUS_CHANGES).counters()).hasSize(4);
    Assertions.assertThat(
            registry.find(TasksCounters.STATUS_CHANGES).counters().stream()
                .mapToDouble(c -> c.count())
                .sum())
        .isEqualTo(1);
  }

  private double creations(String priority, String reminder) {
    return registry
        .get(TasksCounters.CREATIONS)
        .tag("priority", priority)
        .tag("reminder", reminder)
        .counter()
        .count();
  }

  private double changes(String from, String to) {
    return registry
        .get(TasksCounters.STATUS_CHANGES)
        .tag("from", from)
        .tag("to", to)
        .counter()
        .count();
  }
}
