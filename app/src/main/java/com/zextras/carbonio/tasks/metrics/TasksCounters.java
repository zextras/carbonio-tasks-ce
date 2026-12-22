// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.metrics;

import com.zextras.carbonio.tasks.dal.dao.Priority;
import com.zextras.carbonio.tasks.dal.dao.Status;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Startup
@ApplicationScoped
public class TasksCounters {

  static final String CREATIONS = "carbonio.tasks.creations";
  static final String STATUS_CHANGES = "carbonio.tasks.status.changes";

  public record TaskCreation(Priority priority, boolean reminder) {}

  public record TaskStatusChange(Status from, Status to) {}

  static final Map<Status, Set<Status>> REACHABLE_CHANGES =
      Map.of(
          Status.OPEN, EnumSet.of(Status.COMPLETE, Status.TRASH),
          Status.COMPLETE, EnumSet.of(Status.OPEN, Status.TRASH));

  private final Map<Priority, Map<Boolean, Counter>> creations = new EnumMap<>(Priority.class);
  private final Map<Status, Map<Status, Counter>> statusChanges = new EnumMap<>(Status.class);

  @Inject
  public TasksCounters(MeterRegistry meterRegistry) {
    for (Priority priority : Priority.values()) {
      for (boolean reminder : new boolean[] {false, true}) {
        creations
            .computeIfAbsent(priority, p -> new HashMap<>())
            .put(
                reminder,
                Counter.builder(CREATIONS)
                    .description("Tasks created, by priority and by presence of a reminder")
                    .tag("priority", label(priority))
                    .tag("reminder", String.valueOf(reminder))
                    .register(meterRegistry));
      }
    }
    REACHABLE_CHANGES.forEach(
        (from, targets) ->
            targets.forEach(
                to ->
                    statusChanges
                        .computeIfAbsent(from, f -> new EnumMap<>(Status.class))
                        .put(
                            to,
                            Counter.builder(STATUS_CHANGES)
                                .description(
                                    "Status changes of existing tasks, by old and new status")
                                .tag("from", label(from))
                                .tag("to", label(to))
                                .register(meterRegistry))));
  }

  void onCreation(@Observes(during = TransactionPhase.AFTER_SUCCESS) TaskCreation creation) {
    creations.get(creation.priority()).get(creation.reminder()).increment();
  }

  void onStatusChange(@Observes(during = TransactionPhase.AFTER_SUCCESS) TaskStatusChange change) {
    Map<Status, Counter> byTarget = statusChanges.get(change.from());
    Counter counter = byTarget == null ? null : byTarget.get(change.to());
    if (counter != null) {
      counter.increment();
    }
  }

  static String label(Enum<?> value) {
    return value.name().toLowerCase(Locale.ROOT);
  }
}
