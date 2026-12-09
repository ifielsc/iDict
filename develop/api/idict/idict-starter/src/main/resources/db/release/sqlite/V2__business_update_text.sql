-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
-- V1 already uses TEXT. Preserve the former API's local second-resolution representation.
UPDATE ifd_object_note
SET business_updated_at = strftime('%Y-%m-%d %H:%M:%S', business_updated_at)
WHERE business_updated_at IS NOT NULL
  AND strftime('%Y-%m-%d %H:%M:%S', business_updated_at) IS NOT NULL;
