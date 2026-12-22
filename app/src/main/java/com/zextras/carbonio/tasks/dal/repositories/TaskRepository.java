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

  public List<StatusPriorityCount> countByStatusAndPriority() {
    return getEntityManager()
        .createQuery(
            "select t.status, t.priority, count(t) from Task t group by t.status, t.priority",
            Object[].class)
        .getResultStream()
        .map(row -> new StatusPriorityCount((Status) row[0], (Priority) row[1], (Long) row[2]))
        .toList();
  }

  public List<ReminderCount> countRemindersOutsideTrash(Instant now) {
    return getEntityManager()
        .createQuery(
            "select case when t.reminderAt > :now then true else false end,"
                + " coalesce(t.reminderAllDay, false), count(t) from Task t"
                + " where t.reminderAt is not null and t.status <> :trash"
                + " group by 1, 2",
            Object[].class)
        .setParameter("now", now)
        .setParameter("trash", Status.TRASH)
        .getResultStream()
        .map(row -> new ReminderCount((Boolean) row[0], (Boolean) row[1], (Long) row[2]))
        .toList();
  }

  public long countOwners() {
    return getEntityManager()
        .createQuery(
            "select count(distinct t.userId) from Task t where t.status <> :trash", Long.class)
        .setParameter("trash", Status.TRASH)
        .getSingleResult();
  }

  public long countCreatorsSince(Instant since) {
    return getEntityManager()
        .createQuery(
            "select count(distinct t.userId) from Task t where t.createdAt >= :since", Long.class)
        .setParameter("since", since)
        .getSingleResult();
  }
}
