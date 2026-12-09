-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
ALTER TABLE ifd_object_note ADD business_updated_text VARCHAR(128) NULL;
UPDATE ifd_object_note SET business_updated_text = DATE_FORMAT(business_updated_at, '%Y-%m-%d %H:%i:%s');
ALTER TABLE ifd_object_note DROP COLUMN business_updated_at;
ALTER TABLE ifd_object_note RENAME COLUMN business_updated_text TO business_updated_at;
