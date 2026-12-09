-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
ALTER TABLE ifd_object_note ADD business_updated_text NVARCHAR(128) NULL;
GO
UPDATE ifd_object_note SET business_updated_text = CONVERT(NVARCHAR(19), business_updated_at, 120);
ALTER TABLE ifd_object_note DROP COLUMN business_updated_at;
EXEC sp_rename 'ifd_object_note.business_updated_text', 'business_updated_at', 'COLUMN';
