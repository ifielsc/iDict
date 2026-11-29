-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
-- iDict 1.0.0 initial release. Current schema only; no user data or credentials.

CREATE TABLE ifd_id_alloc (
    entity_key VARCHAR(64) NOT NULL,
    next_value BIGINT NOT NULL,
    CONSTRAINT pk_ifd_id_alloc PRIMARY KEY(entity_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_user (
    id BIGINT NOT NULL,
    login_name VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    enabled TINYINT NOT NULL,
    locale VARCHAR(16) NOT NULL,
    auth_version BIGINT NOT NULL,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    display_name VARCHAR(128) NULL,
    department VARCHAR(128) NULL,
    phone VARCHAR(32) NULL,
    email VARCHAR(254) NULL,
    remark VARCHAR(1000) NULL,
    CONSTRAINT pk_ifd_user PRIMARY KEY(id),
    CONSTRAINT uk_ifd_user_login UNIQUE(login_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_role (
    id BIGINT NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    enabled TINYINT NOT NULL,
    system_admin TINYINT NOT NULL,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_role PRIMARY KEY(id),
    CONSTRAINT uk_ifd_role_code UNIQUE(code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_audit_log (
    id BIGINT NOT NULL,
    actor_id BIGINT NULL,
    action VARCHAR(64) NOT NULL,
    target_id BIGINT NULL,
    occurred_at DATETIME NOT NULL,
    result_code VARCHAR(64) NOT NULL,
    summary VARCHAR(512),
    target_type VARCHAR(32),
    source_id BIGINT,
    source_name VARCHAR(256),
    trace_id VARCHAR(64),
    actor_name VARCHAR(128),
    target_name VARCHAR(512),
    CONSTRAINT pk_ifd_audit PRIMARY KEY(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_datasource (
    id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    enabled TINYINT NOT NULL,
    schema_name VARCHAR(128) NOT NULL,
    row_revision BIGINT NOT NULL,
    content_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    last_sync_at DATETIME,
    CONSTRAINT pk_ifd_p2_0 PRIMARY KEY(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_export_file (
    id BIGINT NOT NULL,
    requested_by BIGINT NOT NULL,
    format VARCHAR(16) NOT NULL,
    locale VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    request_json LONGTEXT NOT NULL,
    manifest_json LONGTEXT NOT NULL,
    policy_version VARCHAR(64) NOT NULL,
    object_count INTEGER NOT NULL,
    started_at DATETIME(6) NOT NULL,
    finished_at DATETIME(6),
    expires_at DATETIME(6) NOT NULL,
    error_code VARCHAR(64),
    storage_key VARCHAR(32) NOT NULL,
    CONSTRAINT pk_ifd_export_file PRIMARY KEY(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_instance_guard (
    id INT NOT NULL,
    CONSTRAINT pk_ifd_instance_guard PRIMARY KEY (id),
    CONSTRAINT ck_ifd_instance_guard CHECK (id = 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    CONSTRAINT pk_ifd_user_role PRIMARY KEY(user_id,role_id),
    CONSTRAINT fk_ifd_ur_user FOREIGN KEY(user_id) REFERENCES ifd_user(id),
    CONSTRAINT fk_ifd_ur_role FOREIGN KEY(role_id) REFERENCES ifd_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_connection (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    purpose VARCHAR(32) NOT NULL,
    db_type VARCHAR(32) NOT NULL,
    host VARCHAR(253) NOT NULL,
    port INTEGER NOT NULL,
    database_name VARCHAR(128) NOT NULL,
    username VARCHAR(128) NOT NULL,
    credential_cipher LONGTEXT,
    tls TINYINT NOT NULL,
    CONSTRAINT pk_ifd_p2_1 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_1_0 UNIQUE(source_id,purpose),
    CONSTRAINT fk_ifd_p2_1_1 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_object (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    resource_key VARCHAR(64) NOT NULL,
    identity_json LONGTEXT NOT NULL,
    catalog_name VARCHAR(128),
    schema_name VARCHAR(128),
    object_type VARCHAR(32) NOT NULL,
    object_name VARCHAR(512) NOT NULL,
    routine_signature LONGTEXT,
    source_comment LONGTEXT,
    definition_text LONGTEXT,
    definition_status VARCHAR(32) NOT NULL,
    structure_hash VARCHAR(64) NOT NULL,
    properties_json LONGTEXT NOT NULL,
    updated_at DATETIME NOT NULL,
    schema_key VARCHAR(64),
    CONSTRAINT pk_ifd_p2_2 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_2_0 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p2_2_1 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_task_run (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    requested_by BIGINT NOT NULL,
    task_type VARCHAR(32) NOT NULL,
    trigger_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    started_at DATETIME NOT NULL,
    finished_at DATETIME,
    total_count INTEGER NOT NULL,
    success_count INTEGER NOT NULL,
    failure_count INTEGER NOT NULL,
    added_count INTEGER NOT NULL,
    changed_count INTEGER NOT NULL,
    deleted_count INTEGER NOT NULL,
    error_code VARCHAR(64),
    warning_code VARCHAR(64),
    diff_log_ref VARCHAR(128),
    CONSTRAINT pk_ifd_p2_10 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_10_0 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_object_note (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    resource_key VARCHAR(64) NOT NULL,
    comment_mode VARCHAR(32) NOT NULL,
    comment_override LONGTEXT,
    description LONGTEXT,
    update_frequency VARCHAR(128),
    business_updated_at DATETIME,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    visible_to_users TINYINT(1) DEFAULT 1 NOT NULL,
    CONSTRAINT pk_ifd_p3_0 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_0 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p3_0 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_column_note (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    resource_key VARCHAR(64) NOT NULL,
    column_key VARCHAR(64) NOT NULL,
    comment_mode VARCHAR(32) NOT NULL,
    comment_override LONGTEXT,
    description LONGTEXT,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    field_label_override TEXT,
    field_remark_override TEXT,
    field_pair_set INTEGER DEFAULT 0 NOT NULL,
    CONSTRAINT pk_ifd_p3_1 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_1 UNIQUE(source_id,column_key),
    CONSTRAINT fk_ifd_p3_1 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_attachment (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    owner_resource_key VARCHAR(64) NOT NULL,
    storage_key VARCHAR(64) NOT NULL,
    mime_type VARCHAR(128) NOT NULL,
    size_bytes BIGINT NOT NULL,
    original_name VARCHAR(128) NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_p3_2 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_2 UNIQUE(storage_key),
    CONSTRAINT fk_ifd_p3_2 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_category (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    parent_id BIGINT,
    name VARCHAR(128) NOT NULL,
    sort_order INTEGER NOT NULL,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_p3_3 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p3_3 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_object_category (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    resource_key VARCHAR(64) NOT NULL,
    category_id BIGINT,
    assignment_origin VARCHAR(32) NOT NULL,
    row_revision BIGINT NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_p3_4 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_4 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p3_4 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_rule (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    kind VARCHAR(32) NOT NULL,
    name VARCHAR(128) NOT NULL,
    priority INTEGER NOT NULL,
    enabled TINYINT NOT NULL,
    condition_json LONGTEXT NOT NULL,
    category_id BIGINT NULL,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    action_json LONGTEXT,
    CONSTRAINT pk_ifd_p3_5 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p3_5 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_grant (
    id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    action VARCHAR(32) NOT NULL,
    effect VARCHAR(32) NOT NULL,
    scope_type VARCHAR(32) NOT NULL,
    source_id BIGINT,
    schema_key VARCHAR(64),
    resource_key VARCHAR(64),
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_p3_6 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p3_6 FOREIGN KEY(role_id) REFERENCES ifd_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_sample_config (
    source_id BIGINT NOT NULL,
    account_mode VARCHAR(32) NOT NULL,
    store_type VARCHAR(32) NOT NULL,
    row_revision BIGINT NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_p4_0 PRIMARY KEY(source_id),
    CONSTRAINT fk_ifd_p4_0 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_sample (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    resource_key VARCHAR(64) NOT NULL,
    store_type VARCHAR(32) NOT NULL,
    schema_hash VARCHAR(64) NOT NULL,
    rule_hash VARCHAR(64) NOT NULL,
    sampled_at DATETIME NOT NULL,
    row_count INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    payload LONGTEXT,
    error_code VARCHAR(64),
    CONSTRAINT pk_ifd_p4_2 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p4_2 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p4_2 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_schedule (
    id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    task_type VARCHAR(32) NOT NULL,
    cron VARCHAR(128) NOT NULL,
    enabled TINYINT NOT NULL,
    requested_by BIGINT NOT NULL,
    row_revision BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_ifd_p4_3 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p4_3 UNIQUE(source_id,task_type),
    CONSTRAINT fk_ifd_p4_3 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_export_source (
    export_id BIGINT NOT NULL,
    source_id BIGINT NOT NULL,
    CONSTRAINT pk_ifd_export_source PRIMARY KEY(export_id,source_id),
    CONSTRAINT fk_ifd_export_file FOREIGN KEY(export_id) REFERENCES ifd_export_file(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_comment_policy (
    source_id BIGINT NOT NULL,
    parse_type VARCHAR(16) NOT NULL,
    rule_text VARCHAR(500),
    row_revision BIGINT NOT NULL,
    CONSTRAINT pk_ifd_comment_policy PRIMARY KEY(source_id),
    CONSTRAINT fk_ifd_comment_policy FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_read_account (
    source_id BIGINT NOT NULL,
    username VARCHAR(128) NOT NULL,
    credential_cipher TEXT,
    CONSTRAINT pk_ifd_read_account PRIMARY KEY(source_id),
    CONSTRAINT fk_ifd_read_account FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_column (
    id BIGINT NOT NULL,
    object_id BIGINT NOT NULL,
    column_key VARCHAR(64) NOT NULL,
    name VARCHAR(512) NOT NULL,
    ordinal INTEGER NOT NULL,
    raw_type VARCHAR(512) NOT NULL,
    normalized_type VARCHAR(32) NOT NULL,
    length_value BIGINT,
    precision_value INTEGER,
    scale_value INTEGER,
    nullable_flag TINYINT,
    default_expr LONGTEXT,
    identity_expr LONGTEXT,
    source_comment LONGTEXT,
    properties_json LONGTEXT NOT NULL,
    CONSTRAINT pk_ifd_p2_3 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_3_0 UNIQUE(object_id,column_key),
    CONSTRAINT fk_ifd_p2_3_1 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_constraint (
    id BIGINT NOT NULL,
    object_id BIGINT NOT NULL,
    name VARCHAR(512),
    kind VARCHAR(32) NOT NULL,
    expression LONGTEXT,
    reference_json LONGTEXT,
    update_rule VARCHAR(32),
    delete_rule VARCHAR(32),
    CONSTRAINT pk_ifd_p2_4 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_4_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_index (
    id BIGINT NOT NULL,
    object_id BIGINT NOT NULL,
    name VARCHAR(512) NOT NULL,
    unique_flag TINYINT NOT NULL,
    method VARCHAR(128),
    predicate LONGTEXT,
    properties_json LONGTEXT NOT NULL,
    CONSTRAINT pk_ifd_p2_6 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_6_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_parameter (
    id BIGINT NOT NULL,
    object_id BIGINT NOT NULL,
    ordinal INTEGER NOT NULL,
    name VARCHAR(512),
    mode VARCHAR(32) NOT NULL,
    raw_type VARCHAR(512),
    default_expr LONGTEXT,
    CONSTRAINT pk_ifd_p2_8 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_8_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_dependency (
    id BIGINT NOT NULL,
    object_id BIGINT NOT NULL,
    referenced_locator LONGTEXT NOT NULL,
    kind VARCHAR(32) NOT NULL,
    CONSTRAINT pk_ifd_p2_9 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_9_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_constraint_column (
    id BIGINT NOT NULL,
    constraint_id BIGINT NOT NULL,
    ordinal INTEGER NOT NULL,
    column_name VARCHAR(512),
    referenced_column_name VARCHAR(512),
    CONSTRAINT pk_ifd_p2_5 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_5_0 UNIQUE(constraint_id,ordinal),
    CONSTRAINT fk_ifd_p2_5_1 FOREIGN KEY(constraint_id) REFERENCES ifd_meta_constraint(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ifd_meta_index_column (
    id BIGINT NOT NULL,
    index_id BIGINT NOT NULL,
    ordinal INTEGER NOT NULL,
    column_name VARCHAR(512),
    expression LONGTEXT,
    direction VARCHAR(16),
    included_flag TINYINT NOT NULL,
    CONSTRAINT pk_ifd_p2_7 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_7_0 UNIQUE(index_id,ordinal),
    CONSTRAINT fk_ifd_p2_7_1 FOREIGN KEY(index_id) REFERENCES ifd_meta_index(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_ifd_ur_role ON ifd_user_role(role_id);
CREATE INDEX idx_ifd_meta_source ON ifd_meta_object(source_id,object_type);
CREATE INDEX idx_ifd_task_source ON ifd_task_run(source_id,id);
CREATE INDEX idx_ifd_grant_role ON ifd_grant(role_id,action);
CREATE INDEX idx_ifd_grant_source ON ifd_grant(source_id);
CREATE INDEX idx_ifd_attachment_owner ON ifd_attachment(source_id,owner_resource_key);
CREATE INDEX idx_ifd_export_owner ON ifd_export_file(requested_by,started_at);
CREATE INDEX idx_ifd_export_source ON ifd_export_source(source_id);
CREATE INDEX idx_ifd_audit_time ON ifd_audit_log(occurred_at,id);
CREATE INDEX idx_ifd_audit_actor ON ifd_audit_log(actor_id,occurred_at,id);
CREATE INDEX idx_ifd_audit_source ON ifd_audit_log(source_id,occurred_at,id);
CREATE INDEX idx_ifd_audit_action ON ifd_audit_log(action,occurred_at,id);

INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('attachment',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('audit',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('category',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('column_note',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('connection',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('export',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('grant',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('object',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('object_category',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('object_note',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('part',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('role',3);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('rule',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('sample',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('schedule',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('source',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('task',1);
INSERT INTO ifd_id_alloc(entity_key,next_value) VALUES('user',1);

INSERT INTO ifd_role(id,code,name,enabled,system_admin,row_revision,created_at,updated_at) VALUES(1,'SYSTEM_ADMIN','System administrator',1,1,1,'2026-11-06 00:00:00','2026-11-06 00:00:00');
INSERT INTO ifd_role(id,code,name,enabled,system_admin,row_revision,created_at,updated_at) VALUES(2,'VIEWER','Viewer',1,0,1,'2026-11-06 00:00:00','2026-11-06 00:00:00');
INSERT INTO ifd_instance_guard(id) VALUES(1);
