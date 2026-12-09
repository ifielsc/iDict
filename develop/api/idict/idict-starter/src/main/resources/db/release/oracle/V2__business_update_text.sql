-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
ALTER TABLE ifd_object_note ADD business_updated_text NVARCHAR2(128);
UPDATE ifd_object_note SET business_updated_text = TO_CHAR(business_updated_at, 'YYYY-MM-DD HH24:MI:SS', 'NLS_DATE_LANGUAGE=American');
ALTER TABLE ifd_object_note DROP COLUMN business_updated_at;
ALTER TABLE ifd_object_note RENAME COLUMN business_updated_text TO business_updated_at;
