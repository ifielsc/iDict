-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
-- Synthetic objects only; execute as the fixture owner in the registered isolated database.
USE idict_fixture;
CREATE TABLE parent (tenant_id int NOT NULL,id int NOT NULL,display_name varchar(80) COMMENT '显示名称',PRIMARY KEY(tenant_id,id)) COMMENT='合成客户表';
CREATE TABLE orders (id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id int NOT NULL,parent_id int NOT NULL,amount decimal(15,3) DEFAULT 0,note varchar(100),CONSTRAINT chk_amount CHECK(amount>=0),CONSTRAINT fk_parent FOREIGN KEY(tenant_id,parent_id) REFERENCES parent(tenant_id,id));
CREATE INDEX idx_note ON orders(note(20),amount DESC);
CREATE TABLE `Quoted表` (`UserID` int,`描述` text,payload json);
CREATE VIEW order_view AS SELECT id,amount,note FROM orders;
CREATE FUNCTION calculate(v int) RETURNS int DETERMINISTIC RETURN v+1;
CREATE PROCEDURE adjust(IN v int) SELECT v;
CREATE TRIGGER audit_row BEFORE INSERT ON orders FOR EACH ROW SET NEW.amount=GREATEST(NEW.amount,0);

