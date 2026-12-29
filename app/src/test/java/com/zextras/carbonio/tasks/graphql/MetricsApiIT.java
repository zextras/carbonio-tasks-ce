// SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only

package com.zextras.carbonio.tasks.graphql;

import com.zextras.carbonio.tasks.StackTestResource;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import java.sql.DriverManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MetricsApiIT extends AbstractTasksIT {

  private static final String PROMETHEUS_TEXT = "text/plain;version=0.0.4";
  private static final Pattern SAMPLE =
      Pattern.compile("^([a-zA-Z_:][a-zA-Z0-9_:]*)(\\{([^}]*)\\})? (\\S+)$", Pattern.MULTILINE);
  private static final Pattern LABEL = Pattern.compile("([a-zA-Z_][a-zA-Z0-9_]*)=\"([^\"]*)\"");

  @BeforeEach
  void cleanUp() throws Exception {
    try (var conn =
            DriverManager.getConnection(StackTestResource.POSTGRES_JDBC_URL, "test", "test");
        var stmt = conn.createStatement()) {
      stmt.execute("DELETE FROM task");
    }
  }

  @Test
  void scrapeExposesTheTasksContractWithTheServiceTag() {
    String body = scrape();

    Assertions.assertThat(body)
        .contains("carbonio_tasks_creations_total{")
        .contains("carbonio_tasks_status_changes_total{")
        .contains("carbonio_usage_tasks_tasks{")
        .contains("carbonio_usage_tasks_reminders{")
        .contains("carbonio_usage_tasks_owners{")
        .contains("carbonio_usage_tasks_active_users_last1d{")
        .contains("carbonio_usage_tasks_active_users_last7d{")
        .contains("carbonio_usage_tasks_active_users_last30d{")
        .contains("service=\"carbonio-tasks\"");
    for (String priority : new String[] {"low", "medium", "high"}) {
      for (String reminder : new String[] {"true", "false"}) {
        Assertions.assertThat(
                value(
                    body,
                    "carbonio_tasks_creations_total",
                    "priority",
                    priority,
                    "reminder",
                    reminder))
            .isNotNull();
      }
    }
    Assertions.assertThat(
            value(body, "carbonio_tasks_status_changes_total", "from", "open", "to", "complete"))
        .isNotNull();
    Assertions.assertThat(
            value(body, "carbonio_tasks_status_changes_total", "from", "complete", "to", "trash"))
        .isNotNull();
  }

  @Test
  void countersFollowCommittedCreationsAndStatusChanges() {
    String before = scrape();
    double highWithReminder =
        value(before, "carbonio_tasks_creations_total", "priority", "high", "reminder", "true");
    double mediumWithout =
        value(before, "carbonio_tasks_creations_total", "priority", "medium", "reminder", "false");
    double openToComplete =
        value(before, "carbonio_tasks_status_changes_total", "from", "open", "to", "complete");
    double completeToOpen =
        value(before, "carbonio_tasks_status_changes_total", "from", "complete", "to", "open");
    double completeToTrash =
        value(before, "carbonio_tasks_status_changes_total", "from", "complete", "to", "trash");

    long reminderAt = Instant.now().plus(2, ChronoUnit.DAYS).toEpochMilli();
    String reminded =
        graphql(
                "mutation { createTask(newTask: {title: \\\"reminded\\\", priority: HIGH,"
                    + " reminderAt: "
                    + reminderAt
                    + ", reminderAllDay: false}) { id } }")
            .get("createTask");
    String plain =
        graphql("mutation { createTask(newTask: {title: \\\"plain\\\"}) { id } }")
            .get("createTask");
    graphql("mutation { createTask(newTask: {title: \\\"" + "x".repeat(1025) + "\\\"}) { id } }");

    graphql(update(plain, "COMPLETE"));
    graphql(update(plain, "COMPLETE"));
    graphql(update(plain, "OPEN"));
    graphql(update(reminded, "COMPLETE"));
    graphql("mutation { trashTask(taskId: \\\"" + reminded + "\\\") }");
    graphql("mutation { trashTask(taskId: \\\"" + reminded + "\\\") }");

    String after = scrape();
    Assertions.assertThat(
            value(after, "carbonio_tasks_creations_total", "priority", "high", "reminder", "true"))
        .isEqualTo(highWithReminder + 1);
    Assertions.assertThat(
            value(
                after, "carbonio_tasks_creations_total", "priority", "medium", "reminder", "false"))
        .isEqualTo(mediumWithout + 1);
    Assertions.assertThat(
            value(after, "carbonio_tasks_status_changes_total", "from", "open", "to", "complete"))
        .isEqualTo(openToComplete + 2);
    Assertions.assertThat(
            value(after, "carbonio_tasks_status_changes_total", "from", "complete", "to", "open"))
        .isEqualTo(completeToOpen + 1);
    Assertions.assertThat(
            value(after, "carbonio_tasks_status_changes_total", "from", "complete", "to", "trash"))
        .isEqualTo(completeToTrash + 1);
    Assertions.assertThat(
            value(
                after,
                "carbonio_graphql_operations_seconds_count",
                "field",
                "createTask",
                "outcome",
                "SUCCESS"))
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  void usageGaugesMatchTheDatabaseAfterARefresh() throws Exception {
    long future = Instant.now().plus(3, ChronoUnit.DAYS).toEpochMilli();
    long past = Instant.now().minus(3, ChronoUnit.DAYS).toEpochMilli();
    graphql(
        "mutation { createTask(newTask: {title: \\\"a\\\", priority: HIGH, reminderAt: "
            + future
            + ", reminderAllDay: true}) { id } }");
    graphql(
        "mutation { createTask(newTask: {title: \\\"b\\\", priority: HIGH, reminderAt: "
            + past
            + ", reminderAllDay: false}) { id } }");
    String done =
        graphql("mutation { createTask(newTask: {title: \\\"c\\\", priority: LOW}) { id } }")
            .get("createTask");
    graphql(update(done, "COMPLETE"));
    String trashed =
        graphql(
                "mutation { createTask(newTask: {title: \\\"d\\\", reminderAt: "
                    + future
                    + ", reminderAllDay: false}) { id } }")
            .get("createTask");
    graphql("mutation { trashTask(taskId: \\\"" + trashed + "\\\") }");

    List<Expected> expected =
        List.of(
            new Expected(1, "carbonio_usage_tasks_tasks", "status", "trash", "priority", "medium"),
            new Expected(2, "carbonio_usage_tasks_tasks", "status", "open", "priority", "high"),
            new Expected(1, "carbonio_usage_tasks_tasks", "status", "complete", "priority", "low"),
            new Expected(0, "carbonio_usage_tasks_tasks", "status", "open", "priority", "low"),
            new Expected(
                1, "carbonio_usage_tasks_reminders", "state", "upcoming", "all_day", "true"),
            new Expected(1, "carbonio_usage_tasks_reminders", "state", "past", "all_day", "false"),
            new Expected(
                0, "carbonio_usage_tasks_reminders", "state", "upcoming", "all_day", "false"),
            new Expected(1, "carbonio_usage_tasks_owners"),
            new Expected(1, "carbonio_usage_tasks_active_users_last1d"),
            new Expected(1, "carbonio_usage_tasks_active_users_last7d"),
            new Expected(1, "carbonio_usage_tasks_active_users_last30d"));

    long deadline = System.nanoTime() + 30_000_000_000L;
    List<String> mismatches;
    do {
      String body = scrape();
      mismatches =
          expected.stream()
              .filter(e -> !Double.valueOf(e.value()).equals(value(body, e.name(), e.labels())))
              .map(
                  e ->
                      e.name()
                          + Arrays.toString(e.labels())
                          + " expected "
                          + e.value()
                          + " but was "
                          + value(body, e.name(), e.labels()))
              .toList();
      if (mismatches.isEmpty()) {
        break;
      }
      Thread.sleep(500);
    } while (System.nanoTime() < deadline);

    Assertions.assertThat(mismatches).as("usage gauges after a refresh").isEmpty();
  }

  private record Expected(double value, String name, String... labels) {}

  @Test
  void anUnexpectedExceptionIsCountedOnceWithTheCallAndTheExceptionClass() {
    String before = scrape();
    double unexpected = unexpectedTotal(before);
    Double getTask = unexpectedGetTask(before);

    graphql("query { getTask(taskId: \\\"not-a-uuid\\\") { id } }");

    String after = scrape();
    Assertions.assertThat(unexpectedGetTask(after)).isEqualTo(getTask == null ? 1 : getTask + 1);
    Assertions.assertThat(unexpectedTotal(after)).isEqualTo(unexpected + 1);
  }

  @Test
  void businessAndValidationErrorsAreNotCounted() {
    double unexpected = unexpectedTotal(scrape());

    graphql("query { getTask(taskId: \\\"" + java.util.UUID.randomUUID() + "\\\") { id } }");
    graphql("query { doesNotExist }");
    graphql("query { findTasks { id } }");

    Assertions.assertThat(unexpectedTotal(scrape())).isEqualTo(unexpected);
  }

  private static Double unexpectedGetTask(String body) {
    return value(
        body,
        "carbonio_unexpected_exceptions_total",
        "api",
        "graphql",
        "call",
        "getTask",
        "exception",
        "IllegalArgumentException");
  }

  private static double unexpectedTotal(String body) {
    double total = 0;
    Matcher sample = SAMPLE.matcher(body);
    while (sample.find()) {
      if (sample.group(1).equals("carbonio_unexpected_exceptions_total")) {
        total += Double.parseDouble(sample.group(4));
      }
    }
    return total;
  }

  @Test
  void scrapeIsNotBehindTheGraphqlAuthentication() {
    RestAssured.given()
        .header("Accept", PROMETHEUS_TEXT)
        .get("/internal/metrics")
        .then()
        .statusCode(200);
  }

  private static String update(String taskId, String status) {
    return "mutation { updateTask(updateTask: {id: \\\""
        + taskId
        + "\\\", status: "
        + status
        + "}) { id } }";
  }

  private static Map<String, String> graphql(String query) {
    Map<String, Object> data =
        RestAssured.given()
            .contentType(ContentType.JSON)
            .cookie("ZM_AUTH_TOKEN", StackTestResource.AUTH_TOKEN)
            .body("{\"query\": \"" + query + "\"}")
            .post("/graphql")
            .then()
            .statusCode(200)
            .extract()
            .path("data");
    Map<String, String> ids = new java.util.HashMap<>();
    if (data != null) {
      data.forEach(
          (field, value) -> {
            if (value instanceof Map<?, ?> map && map.get("id") != null) {
              ids.put(field, map.get("id").toString());
            } else if (value instanceof String id) {
              ids.put(field, id);
            }
          });
    }
    return ids;
  }

  private static String scrape() {
    return RestAssured.given()
        .header("Accept", PROMETHEUS_TEXT)
        .get("/internal/metrics")
        .then()
        .statusCode(200)
        .extract()
        .asString();
  }

  private static Double value(String body, String name, String... labels) {
    Matcher sample = SAMPLE.matcher(body);
    while (sample.find()) {
      if (!sample.group(1).equals(name)) {
        continue;
      }
      Map<String, String> found = new java.util.HashMap<>();
      if (sample.group(3) != null) {
        Matcher label = LABEL.matcher(sample.group(3));
        while (label.find()) {
          found.put(label.group(1), label.group(2));
        }
      }
      boolean matches = true;
      for (int i = 0; i < labels.length; i += 2) {
        matches &= labels[i + 1].equals(found.get(labels[i]));
      }
      if (matches) {
        return Double.valueOf(sample.group(4));
      }
    }
    return null;
  }
}
