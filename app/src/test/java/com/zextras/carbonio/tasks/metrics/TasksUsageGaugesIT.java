// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.metrics;

import com.zextras.carbonio.tasks.StackTestResource;
import com.zextras.carbonio.tasks.dal.dao.Priority;
import com.zextras.carbonio.tasks.dal.dao.Status;
import com.zextras.carbonio.tasks.dal.dao.Task;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(StackTestResource.class)
class TasksUsageGaugesIT {

  private static final String ACTIVE_USER = "00000000-0000-0000-0000-00000000000a";
  private static final String OLD_USER = "00000000-0000-0000-0000-00000000000b";
  private static final String TRASH_ONLY_USER = "00000000-0000-0000-0000-00000000000c";

  @Inject EntityManager entityManager;
  @Inject TasksUsageGauges usageGauges;

  @BeforeEach
  void cleanUp() {
    QuarkusTransaction.requiringNew()
        .run(() -> entityManager.createQuery("delete from Task").executeUpdate());
  }

  @Test
  void everyGaugeReadsTheDatabaseThroughItsOwnTransaction() {
    Instant now = Instant.now();
    Instant future = now.plus(Duration.ofDays(3));
    Instant past = now.minus(Duration.ofDays(3));
    QuarkusTransaction.requiringNew()
        .run(
            () -> {
              task(ACTIVE_USER, Priority.HIGH, Status.OPEN, now, future, true);
              task(ACTIVE_USER, Priority.HIGH, Status.OPEN, now, past, false);
              task(ACTIVE_USER, Priority.LOW, Status.COMPLETE, now, null, null);
              task(ACTIVE_USER, Priority.MEDIUM, Status.TRASH, now, future, false);
              task(OLD_USER, Priority.LOW, Status.OPEN, now.minus(Duration.ofDays(10)), null, null);
              task(
                  TRASH_ONLY_USER,
                  Priority.MEDIUM,
                  Status.TRASH,
                  now.minus(Duration.ofDays(40)),
                  null,
                  null);
            });
    CapturingUsageGauges gauges = new CapturingUsageGauges();

    usageGauges.define(gauges);

    Map<Map<String, String>, Long> tasks = gauges.rowsByTags("carbonio.usage.tasks.tasks");
    Assertions.assertThat(tasks).hasSize(Status.values().length * Priority.values().length);
    Assertions.assertThat(
            tasks.get(CapturingUsageGauges.tags("status", "open", "priority", "high")))
        .isEqualTo(2);
    Assertions.assertThat(tasks.get(CapturingUsageGauges.tags("status", "open", "priority", "low")))
        .isEqualTo(1);
    Assertions.assertThat(
            tasks.get(CapturingUsageGauges.tags("status", "complete", "priority", "low")))
        .isEqualTo(1);
    Assertions.assertThat(
            tasks.get(CapturingUsageGauges.tags("status", "trash", "priority", "medium")))
        .isEqualTo(2);
    Assertions.assertThat(tasks.values().stream().mapToLong(Long::longValue).sum()).isEqualTo(6);

    Map<Map<String, String>, Long> reminders = gauges.rowsByTags("carbonio.usage.tasks.reminders");
    Assertions.assertThat(reminders)
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                CapturingUsageGauges.tags("state", "upcoming", "all_day", "true"),
                1L,
                CapturingUsageGauges.tags("state", "past", "all_day", "false"),
                1L,
                CapturingUsageGauges.tags("state", "upcoming", "all_day", "false"),
                0L,
                CapturingUsageGauges.tags("state", "past", "all_day", "true"),
                0L));

    Assertions.assertThat(gauges.value("carbonio.usage.tasks.owners").longValue()).isEqualTo(2);
    Assertions.assertThat(gauges.value("carbonio.usage.tasks.active.users.last1d").longValue())
        .isEqualTo(1);
    Assertions.assertThat(gauges.value("carbonio.usage.tasks.active.users.last7d").longValue())
        .isEqualTo(1);
    Assertions.assertThat(gauges.value("carbonio.usage.tasks.active.users.last30d").longValue())
        .isEqualTo(2);
  }

  private void task(
      String userId,
      Priority priority,
      Status status,
      Instant createdAt,
      Instant reminderAt,
      Boolean reminderAllDay) {
    entityManager.persist(
        new Task(
            UUID.randomUUID(),
            userId,
            "t",
            null,
            priority,
            status,
            createdAt,
            reminderAt,
            reminderAllDay));
  }
}
