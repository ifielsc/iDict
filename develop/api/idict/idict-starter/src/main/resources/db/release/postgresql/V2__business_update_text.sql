-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
ALTER TABLE ifd_object_note ALTER COLUMN business_updated_at TYPE VARCHAR(128)
USING to_char(business_updated_at, 'YYYY-MM-DD HH24:MI:SS');
