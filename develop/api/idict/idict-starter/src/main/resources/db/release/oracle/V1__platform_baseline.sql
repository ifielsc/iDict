-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
-- iDict 1.0.0 initial release. Current schema only; no user data or credentials.

CREATE TABLE ifd_id_alloc (
    entity_key NVARCHAR2(64) NOT NULL,
    next_value NUMBER(19,0) NOT NULL,
    CONSTRAINT pk_ifd_id_alloc PRIMARY KEY(entity_key)
);

CREATE TABLE ifd_user (
    id NUMBER(19,0) NOT NULL,
    login_name NVARCHAR2(64) NOT NULL,
    password_hash NVARCHAR2(100) NOT NULL,
    enabled NUMBER(1) NOT NULL,
    locale NVARCHAR2(16) NOT NULL,
    auth_version NUMBER(19,0) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    display_name NVARCHAR2(128) NULL,
    department NVARCHAR2(128) NULL,
    phone NVARCHAR2(32) NULL,
    email NVARCHAR2(254) NULL,
    remark NVARCHAR2(1000) NULL,
    CONSTRAINT pk_ifd_user PRIMARY KEY(id),
    CONSTRAINT uk_ifd_user_login UNIQUE(login_name)
);

CREATE TABLE ifd_role (
    id NUMBER(19,0) NOT NULL,
    code NVARCHAR2(64) NOT NULL,
    name NVARCHAR2(128) NOT NULL,
    enabled NUMBER(1) NOT NULL,
    system_admin NUMBER(1) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_role PRIMARY KEY(id),
    CONSTRAINT uk_ifd_role_code UNIQUE(code)
);

CREATE TABLE ifd_audit_log (
    id NUMBER(19,0) NOT NULL,
    actor_id NUMBER(19,0),
    action NVARCHAR2(64) NOT NULL,
    target_id NUMBER(19,0),
    occurred_at TIMESTAMP NOT NULL,
    result_code NVARCHAR2(64) NOT NULL,
    summary NVARCHAR2(512),
    target_type NVARCHAR2(32),
    source_id NUMBER(19,0),
    source_name NVARCHAR2(256),
    trace_id NVARCHAR2(64),
    actor_name NVARCHAR2(128),
    target_name NVARCHAR2(512),
    CONSTRAINT pk_ifd_audit PRIMARY KEY(id)
);

CREATE TABLE ifd_datasource (
    id NUMBER(19,0) NOT NULL,
    name NVARCHAR2(128) NOT NULL,
    enabled NUMBER(1) NOT NULL,
    schema_name NVARCHAR2(128) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    content_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    last_sync_at TIMESTAMP,
    CONSTRAINT pk_ifd_p2_0 PRIMARY KEY(id)
);

CREATE TABLE ifd_export_file (
    id NUMBER(19,0) NOT NULL,
    requested_by NUMBER(19,0) NOT NULL,
    format NVARCHAR2(16) NOT NULL,
    locale NVARCHAR2(16) NOT NULL,
    status NVARCHAR2(32) NOT NULL,
    request_json NCLOB NOT NULL,
    manifest_json NCLOB NOT NULL,
    policy_version NVARCHAR2(64) NOT NULL,
    object_count INTEGER NOT NULL,
    started_at TIMESTAMP NOT NULL,
    finished_at TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    error_code NVARCHAR2(64),
    storage_key NVARCHAR2(32) NOT NULL,
    CONSTRAINT pk_ifd_export_file PRIMARY KEY(id)
);

CREATE TABLE ifd_instance_guard (
    id NUMBER(1) NOT NULL,
    CONSTRAINT pk_ifd_instance_guard PRIMARY KEY (id),
    CONSTRAINT ck_ifd_instance_guard CHECK (id = 1)
);

CREATE TABLE ifd_user_role (
    user_id NUMBER(19,0) NOT NULL,
    role_id NUMBER(19,0) NOT NULL,
    CONSTRAINT pk_ifd_user_role PRIMARY KEY(user_id,role_id),
    CONSTRAINT fk_ifd_ur_user FOREIGN KEY(user_id) REFERENCES ifd_user(id),
    CONSTRAINT fk_ifd_ur_role FOREIGN KEY(role_id) REFERENCES ifd_role(id)
);

CREATE TABLE ifd_connection (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    purpose NVARCHAR2(32) NOT NULL,
    db_type NVARCHAR2(32) NOT NULL,
    host NVARCHAR2(253) NOT NULL,
    port NUMBER(10) NOT NULL,
    database_name NVARCHAR2(128) NOT NULL,
    username NVARCHAR2(128) NOT NULL,
    credential_cipher NCLOB,
    tls NUMBER(1) NOT NULL,
    CONSTRAINT pk_ifd_p2_1 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_1_0 UNIQUE(source_id,purpose),
    CONSTRAINT fk_ifd_p2_1_1 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_object (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    resource_key NVARCHAR2(64) NOT NULL,
    identity_json NCLOB NOT NULL,
    catalog_name NVARCHAR2(128),
    schema_name NVARCHAR2(128),
    object_type NVARCHAR2(32) NOT NULL,
    object_name NVARCHAR2(512) NOT NULL,
    routine_signature NCLOB,
    source_comment NCLOB,
    definition_text NCLOB,
    definition_status NVARCHAR2(32) NOT NULL,
    structure_hash NVARCHAR2(64) NOT NULL,
    properties_json NCLOB NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    schema_key NVARCHAR2(64),
    CONSTRAINT pk_ifd_p2_2 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_2_0 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p2_2_1 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id) ON DELETE CASCADE
);

CREATE TABLE ifd_task_run (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    requested_by NUMBER(19,0) NOT NULL,
    task_type NVARCHAR2(32) NOT NULL,
    trigger_type NVARCHAR2(32) NOT NULL,
    status NVARCHAR2(32) NOT NULL,
    started_at TIMESTAMP NOT NULL,
    finished_at TIMESTAMP,
    total_count NUMBER(10) NOT NULL,
    success_count NUMBER(10) NOT NULL,
    failure_count NUMBER(10) NOT NULL,
    added_count NUMBER(10) NOT NULL,
    changed_count NUMBER(10) NOT NULL,
    deleted_count NUMBER(10) NOT NULL,
    error_code NVARCHAR2(64),
    warning_code NVARCHAR2(64),
    diff_log_ref NVARCHAR2(128),
    CONSTRAINT pk_ifd_p2_10 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_10_0 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id) ON DELETE CASCADE
);

CREATE TABLE ifd_object_note (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    resource_key NVARCHAR2(64) NOT NULL,
    comment_mode NVARCHAR2(32) NOT NULL,
    comment_override NCLOB,
    description NCLOB,
    update_frequency NVARCHAR2(128),
    business_updated_at TIMESTAMP,
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    visible_to_users NUMBER(1) DEFAULT 1 NOT NULL,
    CONSTRAINT pk_ifd_p3_0 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_0 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p3_0 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_column_note (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    resource_key NVARCHAR2(64) NOT NULL,
    column_key NVARCHAR2(64) NOT NULL,
    comment_mode NVARCHAR2(32) NOT NULL,
    comment_override NCLOB,
    description NCLOB,
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    field_label_override NCLOB,
    field_remark_override NCLOB,
    field_pair_set NUMBER(1) DEFAULT 0 NOT NULL,
    CONSTRAINT pk_ifd_p3_1 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_1 UNIQUE(source_id,column_key),
    CONSTRAINT fk_ifd_p3_1 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_attachment (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    owner_resource_key NVARCHAR2(64) NOT NULL,
    storage_key NVARCHAR2(64) NOT NULL,
    mime_type NVARCHAR2(128) NOT NULL,
    size_bytes NUMBER(19,0) NOT NULL,
    original_name NVARCHAR2(128) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_p3_2 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_2 UNIQUE(storage_key),
    CONSTRAINT fk_ifd_p3_2 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_category (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    parent_id NUMBER(19,0),
    name NVARCHAR2(128) NOT NULL,
    sort_order NUMBER(10,0) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_p3_3 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p3_3 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_object_category (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    resource_key NVARCHAR2(64) NOT NULL,
    category_id NUMBER(19,0),
    assignment_origin NVARCHAR2(32) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_p3_4 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p3_4 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p3_4 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_rule (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    kind NVARCHAR2(32) NOT NULL,
    name NVARCHAR2(128) NOT NULL,
    priority NUMBER(10,0) NOT NULL,
    enabled NUMBER(1) NOT NULL,
    condition_json NCLOB NOT NULL,
    category_id NUMBER(19,0),
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    action_json NCLOB,
    CONSTRAINT pk_ifd_p3_5 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p3_5 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_grant (
    id NUMBER(19,0) NOT NULL,
    role_id NUMBER(19,0) NOT NULL,
    action NVARCHAR2(32) NOT NULL,
    effect NVARCHAR2(32) NOT NULL,
    scope_type NVARCHAR2(32) NOT NULL,
    source_id NUMBER(19,0),
    schema_key NVARCHAR2(64),
    resource_key NVARCHAR2(64),
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_p3_6 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p3_6 FOREIGN KEY(role_id) REFERENCES ifd_role(id)
);

CREATE TABLE ifd_sample_config (
    source_id NUMBER(19,0) NOT NULL,
    account_mode NVARCHAR2(32) NOT NULL,
    store_type NVARCHAR2(32) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_p4_0 PRIMARY KEY(source_id),
    CONSTRAINT fk_ifd_p4_0 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_sample (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    resource_key NVARCHAR2(64) NOT NULL,
    store_type NVARCHAR2(32) NOT NULL,
    schema_hash NVARCHAR2(64) NOT NULL,
    rule_hash NVARCHAR2(64) NOT NULL,
    sampled_at TIMESTAMP NOT NULL,
    row_count INTEGER NOT NULL,
    status NVARCHAR2(32) NOT NULL,
    payload NCLOB,
    error_code NVARCHAR2(64),
    CONSTRAINT pk_ifd_p4_2 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p4_2 UNIQUE(source_id,resource_key),
    CONSTRAINT fk_ifd_p4_2 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_schedule (
    id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    task_type NVARCHAR2(32) NOT NULL,
    cron NVARCHAR2(128) NOT NULL,
    enabled NUMBER(1) NOT NULL,
    requested_by NUMBER(19,0) NOT NULL,
    row_revision NUMBER(19,0) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_ifd_p4_3 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p4_3 UNIQUE(source_id,task_type),
    CONSTRAINT fk_ifd_p4_3 FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_export_source (
    export_id NUMBER(19,0) NOT NULL,
    source_id NUMBER(19,0) NOT NULL,
    CONSTRAINT pk_ifd_export_source PRIMARY KEY(export_id,source_id),
    CONSTRAINT fk_ifd_export_file FOREIGN KEY(export_id) REFERENCES ifd_export_file(id)
);

CREATE TABLE ifd_comment_policy (
    source_id NUMBER(19) NOT NULL,
    parse_type NVARCHAR2(16) NOT NULL,
    rule_text NVARCHAR2(500),
    row_revision NUMBER(19) NOT NULL,
    CONSTRAINT pk_ifd_comment_policy PRIMARY KEY(source_id),
    CONSTRAINT fk_ifd_comment_policy FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_read_account (
    source_id NUMBER(19) NOT NULL,
    username NVARCHAR2(128) NOT NULL,
    credential_cipher NCLOB,
    CONSTRAINT pk_ifd_read_account PRIMARY KEY(source_id),
    CONSTRAINT fk_ifd_read_account FOREIGN KEY(source_id) REFERENCES ifd_datasource(id)
);

CREATE TABLE ifd_meta_column (
    id NUMBER(19,0) NOT NULL,
    object_id NUMBER(19,0) NOT NULL,
    column_key NVARCHAR2(64) NOT NULL,
    name NVARCHAR2(512) NOT NULL,
    ordinal NUMBER(10) NOT NULL,
    raw_type NVARCHAR2(512) NOT NULL,
    normalized_type NVARCHAR2(32) NOT NULL,
    length_value NUMBER(19,0),
    precision_value NUMBER(10),
    scale_value NUMBER(10),
    nullable_flag NUMBER(1),
    default_expr NCLOB,
    identity_expr NCLOB,
    source_comment NCLOB,
    properties_json NCLOB NOT NULL,
    CONSTRAINT pk_ifd_p2_3 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_3_0 UNIQUE(object_id,column_key),
    CONSTRAINT fk_ifd_p2_3_1 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_constraint (
    id NUMBER(19,0) NOT NULL,
    object_id NUMBER(19,0) NOT NULL,
    name NVARCHAR2(512),
    kind NVARCHAR2(32) NOT NULL,
    expression NCLOB,
    reference_json NCLOB,
    update_rule NVARCHAR2(32),
    delete_rule NVARCHAR2(32),
    CONSTRAINT pk_ifd_p2_4 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_4_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_index (
    id NUMBER(19,0) NOT NULL,
    object_id NUMBER(19,0) NOT NULL,
    name NVARCHAR2(512) NOT NULL,
    unique_flag NUMBER(1) NOT NULL,
    method NVARCHAR2(128),
    predicate NCLOB,
    properties_json NCLOB NOT NULL,
    CONSTRAINT pk_ifd_p2_6 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_6_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_parameter (
    id NUMBER(19,0) NOT NULL,
    object_id NUMBER(19,0) NOT NULL,
    ordinal NUMBER(10) NOT NULL,
    name NVARCHAR2(512),
    "MODE" NVARCHAR2(32) NOT NULL,
    raw_type NVARCHAR2(512),
    default_expr NCLOB,
    CONSTRAINT pk_ifd_p2_8 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_8_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_dependency (
    id NUMBER(19,0) NOT NULL,
    object_id NUMBER(19,0) NOT NULL,
    referenced_locator NCLOB NOT NULL,
    kind NVARCHAR2(32) NOT NULL,
    CONSTRAINT pk_ifd_p2_9 PRIMARY KEY(id),
    CONSTRAINT fk_ifd_p2_9_0 FOREIGN KEY(object_id) REFERENCES ifd_meta_object(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_constraint_column (
    id NUMBER(19,0) NOT NULL,
    constraint_id NUMBER(19,0) NOT NULL,
    ordinal NUMBER(10) NOT NULL,
    column_name NVARCHAR2(512),
    referenced_column_name NVARCHAR2(512),
    CONSTRAINT pk_ifd_p2_5 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_5_0 UNIQUE(constraint_id,ordinal),
    CONSTRAINT fk_ifd_p2_5_1 FOREIGN KEY(constraint_id) REFERENCES ifd_meta_constraint(id) ON DELETE CASCADE
);

CREATE TABLE ifd_meta_index_column (
    id NUMBER(19,0) NOT NULL,
    index_id NUMBER(19,0) NOT NULL,
    ordinal NUMBER(10) NOT NULL,
    column_name NVARCHAR2(512),
    expression NCLOB,
    direction NVARCHAR2(16),
    included_flag NUMBER(1) NOT NULL,
    CONSTRAINT pk_ifd_p2_7 PRIMARY KEY(id),
    CONSTRAINT uk_ifd_p2_7_0 UNIQUE(index_id,ordinal),
    CONSTRAINT fk_ifd_p2_7_1 FOREIGN KEY(index_id) REFERENCES ifd_meta_index(id) ON DELETE CASCADE
);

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

INSERT INTO ifd_role(id,code,name,enabled,system_admin,row_revision,created_at,updated_at) VALUES(1,'SYSTEM_ADMIN','System administrator',1,1,1,TIMESTAMP '2026-11-06 00:00:00',TIMESTAMP '2026-11-06 00:00:00');
INSERT INTO ifd_role(id,code,name,enabled,system_admin,row_revision,created_at,updated_at) VALUES(2,'VIEWER','Viewer',1,0,1,TIMESTAMP '2026-11-06 00:00:00',TIMESTAMP '2026-11-06 00:00:00');
INSERT INTO ifd_instance_guard(id) VALUES(1);
