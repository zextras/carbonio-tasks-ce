// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.dal.repositories;

import com.zextras.carbonio.tasks.dal.dao.Priority;
import com.zextras.carbonio.tasks.dal.dao.Status;
import com.zextras.carbonio.tasks.dal.dao.Task;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.annotation.Nullable;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Panache repository implementing all CRUD operations on {@link Task} entities. Replaces the old
 * Ebean-based {@code TaskRepositoryEbean}.
 */
@ApplicationScoped
public class TaskRepository implements PanacheRepositoryBase<Task, UUID> {

  private final Clock clock;

  public TaskRepository(Clock clock) {
    this.clock = clock;
  }

  @Transactional
  public Task createTask(
      String userId,
      String title,
      @Nullable String description,
      Priority priority,
      Status status,
      @Nullable Instant reminderAt,
      @Nullable Boolean reminderAllDay) {

    Task newTask =
        new Task(
            UUID.randomUUID(),
            userId,
            title,
            description,
            priority,
            status,
            clock.instant(),
            reminderAt,
            reminderAllDay);

    persist(newTask);
    return newTask;
  }

  public Optional<Task> getTask(UUID taskId, String userId) {
    return find("id = ?1 and userId = ?2 and status != ?3", taskId, userId, Status.TRASH)
        .firstResultOptional();
  }

  public List<Task> getTasks(String userId, @Nullable Priority priority, @Nullable Status status) {
    StringBuilder query = new StringBuilder("userId = ?1");
    java.util.ArrayList<Object> params = new java.util.ArrayList<>();
    params.add(userId);

    if (priority != null) {
      query.append(" and priority = ?").append(params.size() + 1);
      params.add(priority);
    }

    if (status != null) {
      query.append(" and status = ?").append(params.size() + 1);
      params.add(status);
    } else {
      query.append(" and status != ?").append(params.size() + 1);
      params.add(Status.TRASH);
    }

    query.append(" order by createdAt desc");

    return find(query.toString(), params.toArray()).list();
  }

  public record StatusPriorityCount(Status status, Priority priority, long count) {}

  public record ReminderCount(boolean upcoming, boolean allDay, long count) {}

  public static final String COUNT_BY_STATUS_AND_PRIORITY_SQL =
      "select status, priority, count(*) from task group by status, priority";

  public static final String COUNT_REMINDERS_OUTSIDE_TRASH_SQL =
      "select reminder_at > ?, coalesce(reminder_all_day, false), count(*) from task"
          + " where reminder_at is not null and status <> 'TRASH' group by 1, 2";

  public static final String COUNT_OWNERS_SQL =
      "select count(distinct user_id) from task where status <> 'TRASH'";

  public static final String COUNT_CREATORS_SINCE_SQL =
      "select count(distinct user_id) from task where created_at >= ?";

  public List<StatusPriorityCount> countByStatusAndPriority() {
    List<StatusPriorityCount> counts = new ArrayList<>();
    for (Object[] row :
        rows(getEntityManager().createNativeQuery(COUNT_BY_STATUS_AND_PRIORITY_SQL))) {
      Status status = parse(Status.class, row[0]);
      Priority priority = parse(Priority.class, row[1]);
      if (status != null && priority != null) {
        counts.add(new StatusPriorityCount(status, priority, ((Number) row[2]).longValue()));
      }
    }
    return counts;
  }

  public List<ReminderCount> countRemindersOutsideTrash(Instant now) {
    return rows(
            getEntityManager()
                .createNativeQuery(COUNT_REMINDERS_OUTSIDE_TRASH_SQL)
                .setParameter(1, LocalDateTime.ofInstant(now, ZoneOffset.UTC)))
        .stream()
        .map(
            row ->
                new ReminderCount(
                    (Boolean) row[0], (Boolean) row[1], ((Number) row[2]).longValue()))
        .toList();
  }

  public long countOwners() {
    return ((Number) getEntityManager().createNativeQuery(COUNT_OWNERS_SQL).getSingleResult())
        .longValue();
  }

  public long countCreatorsSince(Instant since) {
    return ((Number)
            getEntityManager()
                .createNativeQuery(COUNT_CREATORS_SINCE_SQL)
                .setParameter(1, LocalDateTime.ofInstant(since, ZoneOffset.UTC))
                .getSingleResult())
        .longValue();
  }

  @SuppressWarnings("unchecked")
  private static List<Object[]> rows(jakarta.persistence.Query query) {
    return query.getResultList();
  }

  private static <E extends Enum<E>> E parse(Class<E> type, Object value) {
    try {
      return Enum.valueOf(type, value.toString().trim());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
