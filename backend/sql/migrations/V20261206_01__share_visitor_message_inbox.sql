-- Keep department values on existing messages and allow new messages without a department.
ALTER TABLE portal_message
    MODIFY COLUMN dept_id BIGINT DEFAULT NULL COMMENT '历史接收部门',
    DROP INDEX ix_portal_message_scope,
    ADD INDEX ix_portal_message_status (del_flag, status, create_time, id);
