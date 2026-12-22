// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.metrics;

import com.zextras.carbonio.quarkus.extensions.metrics.core.UsageGauges;
import com.zextras.carbonio.quarkus.extensions.metrics.core.UsageMetrics;
import com.zextras.carbonio.tasks.dal.dao.Priority;
import com.zextras.carbonio.tasks.dal.dao.Status;
import com.zextras.carbonio.tasks.dal.repositories.TaskRepository;
import io.micrometer.core.instrument.Tags;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@ApplicationScoped
public class TasksUsageGauges implements UsageMetrics {

  private static final Duration ACTIVE_WINDOW = Duration.ofDays(30);
  private static final int QUERY_TIMEOUT_SECONDS = 120;

  private enum ReminderState {
    UPCOMING,
    PAST
  }

  private final TaskRepository taskRepository;
  private final Clock clock;

  @Inject
  public TasksUsageGauges(TaskRepository taskRepository, Clock clock) {
    this.taskRepository = taskRepository;
    this.clock = clock;
  }

  @Override
  public void define(UsageGauges gauges) {
    gauges
        .multiGauge("carbonio.usage.tasks.tasks")
        .description("Tasks by status and priority")
        .tagKeys("status", "priority")
        .rows(this::tasksByStatusAndPriority);
    gauges
        .multiGauge("carbonio.usage.tasks.reminders")
        .description(
            "Reminders of tasks not in the trash, by state (upcoming or past) and all-day flag")
        .tagKeys("state", "all_day")
        .rows(this::remindersByStateAndAllDay);
    gauges
        .gauge("carbonio.usage.tasks.owners")
        .description("Distinct users owning at least one task not in the trash")
        .value(() -> inNewTransaction(taskRepository::countOwners));
    gauges
        .gauge("carbonio.usage.tasks.active.creators.last30d")
        .description("Distinct users who created a task in the last 30 days")
        .value(this::activeCreators);
  }

  Map<Tags, Long> tasksByStatusAndPriority() {
    List<TaskRepository.StatusPriorityCount> counts =
        inNewTransaction(taskRepository::countByStatusAndPriority);
    Map<Tags, Long> rows = new LinkedHashMap<>();
    for (Status status : Status.values()) {
      for (Priority priority : Priority.values()) {
        rows.put(statusPriority(status, priority), 0L);
      }
    }
    for (TaskRepository.StatusPriorityCount count : counts) {
      rows.merge(statusPriority(count.status(), count.priority()), count.count(), Long::sum);
    }
    return rows;
  }

  Map<Tags, Long> remindersByStateAndAllDay() {
    Instant now = clock.instant();
    List<TaskRepository.ReminderCount> counts =
        inNewTransaction(() -> taskRepository.countRemindersOutsideTrash(now));
    Map<Tags, Long> rows = new LinkedHashMap<>();
    for (ReminderState state : ReminderState.values()) {
      for (boolean allDay : new boolean[] {false, true}) {
        rows.put(reminder(state, allDay), 0L);
      }
    }
    for (TaskRepository.ReminderCount count : counts) {
      ReminderState state = count.upcoming() ? ReminderState.UPCOMING : ReminderState.PAST;
      rows.merge(reminder(state, count.allDay()), count.count(), Long::sum);
    }
    return rows;
  }

  long activeCreators() {
    Instant since = clock.instant().minus(ACTIVE_WINDOW);
    return inNewTransaction(() -> taskRepository.countCreatorsSince(since));
  }

  private static Tags statusPriority(Status status, Priority priority) {
    return Tags.of(
        "status", TasksCounters.label(status), "priority", TasksCounters.label(priority));
  }

  private static Tags reminder(ReminderState state, boolean allDay) {
    return Tags.of("state", TasksCounters.label(state), "all_day", String.valueOf(allDay));
  }

  private static <T> T inNewTransaction(Supplier<T> query) {
    return QuarkusTransaction.requiringNew().timeout(QUERY_TIMEOUT_SECONDS).call(query::get);
  }
}
