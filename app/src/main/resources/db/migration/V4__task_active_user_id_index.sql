-- SPDX-FileCopyrightText: 2026 Zextras <https://www.zextras.com>
--
-- SPDX-License-Identifier: AGPL-3.0-only

CREATE INDEX IF NOT EXISTS task_table_index_active_user_id ON task (user_id)
  WHERE status <> 'TRASH';
