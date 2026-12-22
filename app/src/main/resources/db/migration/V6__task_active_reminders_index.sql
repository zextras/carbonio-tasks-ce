-- SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
--
-- SPDX-License-Identifier: AGPL-3.0-only

CREATE INDEX IF NOT EXISTS task_table_index_active_reminders ON task (reminder_at) INCLUDE (reminder_all_day)
  WHERE reminder_at IS NOT NULL AND status <> 'TRASH';
