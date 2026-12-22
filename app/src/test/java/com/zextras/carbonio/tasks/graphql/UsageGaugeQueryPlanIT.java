// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.graphql;

import com.zextras.carbonio.tasks.StackTestResource;
import com.zextras.carbonio.tasks.dal.repositories.TaskRepository;
import java.sql.DriverManager;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class UsageGaugeQueryPlanIT extends AbstractTasksIT {

  @Test
  void statusAndPriorityCountsReadOnlyTheirIndex() throws Exception {
    Assertions.assertThat(plan(TaskRepository.COUNT_BY_STATUS_AND_PRIORITY_SQL, false))
        .contains("Index Only Scan using task_table_index_status_priority");
  }

  @Test
  void ownersReadOnlyThePartialIndexOfTasksOutsideTheTrash() throws Exception {
    Assertions.assertThat(plan(TaskRepository.COUNT_OWNERS_SQL, false))
        .contains("Index Only Scan using task_table_index_active_user_id");
  }

  @Test
  void creatorsReadOnlyTheCreationTimeRange() throws Exception {
    Assertions.assertThat(plan(TaskRepository.COUNT_CREATORS_SINCE_SQL, true))
        .contains("Index Only Scan using task_table_index_created_at_user_id")
        .contains("Index Cond: (created_at >= ");
  }

  @Test
  void remindersReadOnlyThePartialIndexOfActiveReminders() throws Exception {
    Assertions.assertThat(plan(TaskRepository.COUNT_REMINDERS_OUTSIDE_TRASH_SQL, true))
        .contains("Index Only Scan using task_table_index_active_reminders");
  }

  private static String plan(String sql, boolean timestampParameter) throws Exception {
    List<String> lines = new ArrayList<>();
    try (var conn =
        DriverManager.getConnection(StackTestResource.POSTGRES_JDBC_URL, "test", "test")) {
      try (var statement = conn.createStatement()) {
        statement.execute("DELETE FROM task");
        statement.execute(
            "INSERT INTO task SELECT gen_random_uuid(), lpad((g % 50)::text, 36, '0'), 't', NULL,"
                + " (ARRAY['LOW','MEDIUM','HIGH'])[1 + g % 3], (ARRAY['OPEN','COMPLETE','TRASH'])[1"
                + " + g % 3], now() - g * interval '1 day', now() + (g - 100) * interval '1 day', g"
                + " % 2 = 0 FROM generate_series(1, 200) g");
        statement.execute("VACUUM ANALYZE task");
      }
      try {
        conn.setAutoCommit(false);
        try (var statement = conn.createStatement()) {
          statement.execute("SET LOCAL enable_seqscan = off");
          statement.execute("SET LOCAL enable_bitmapscan = off");
        }
        try (var statement = conn.prepareStatement("EXPLAIN " + sql)) {
          if (timestampParameter) {
            statement.setTimestamp(
                1, new Timestamp(System.currentTimeMillis() - 30L * 86_400_000L));
          }
          try (var rs = statement.executeQuery()) {
            while (rs.next()) {
              lines.add(rs.getString(1));
            }
          }
        }
        conn.rollback();
      } finally {
        conn.setAutoCommit(true);
        try (var statement = conn.createStatement()) {
          statement.execute("DELETE FROM task");
        }
      }
    }
    return String.join("\n", lines);
  }
}
