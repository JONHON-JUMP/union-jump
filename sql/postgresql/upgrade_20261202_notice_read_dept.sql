-- 通知接收系统叶子、用户已读、发布时间。
-- 历史公告没有接收叶子记录时，仍按全员可见。
-- 接收范围按系统叶子：sub_system_id + workshop_code，对齐业务用户的车间。
-- 存量已发布公告用创建时间回填发布时间。未读只统计用户挂上系统叶子之后发布的公告。

ALTER TABLE system_notice ADD COLUMN IF NOT EXISTS publish_time timestamp without time zone;
COMMENT ON COLUMN system_notice.publish_time IS '发布时间。未读只统计用户挂上系统叶子之后发布的公告';
UPDATE system_notice SET publish_time = create_time WHERE status = 1 AND publish_time IS NULL;

CREATE SEQUENCE IF NOT EXISTS system_notice_dept_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS system_notice_dept (
    id bigint NOT NULL,
    notice_id bigint NOT NULL,
    sub_system_id bigint NOT NULL,
    workshop_code character varying(64) DEFAULT ''::character varying NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    CONSTRAINT pk_system_notice_dept PRIMARY KEY (id)
);

ALTER TABLE system_notice_dept ADD COLUMN IF NOT EXISTS workshop_code character varying(64) DEFAULT ''::character varying NOT NULL;

COMMENT ON TABLE system_notice_dept IS '通知接收系统叶子';
COMMENT ON COLUMN system_notice_dept.notice_id IS '通知编号';
COMMENT ON COLUMN system_notice_dept.sub_system_id IS '叶子所属业务系统编号';
COMMENT ON COLUMN system_notice_dept.workshop_code IS '系统叶子编号，对应业务用户 workshop_id。空表示该系统没有车间叶子';

DROP INDEX IF EXISTS uk_system_notice_dept_live;
CREATE UNIQUE INDEX IF NOT EXISTS uk_system_notice_dept_live
    ON system_notice_dept (notice_id, sub_system_id, workshop_code, tenant_id)
    WHERE deleted = 0;

CREATE SEQUENCE IF NOT EXISTS system_notice_read_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS system_notice_read (
    id bigint NOT NULL,
    notice_id bigint NOT NULL,
    user_id bigint NOT NULL,
    read_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    CONSTRAINT pk_system_notice_read PRIMARY KEY (id)
);

COMMENT ON TABLE system_notice_read IS '通知已读记录';
COMMENT ON COLUMN system_notice_read.notice_id IS '通知编号';
COMMENT ON COLUMN system_notice_read.user_id IS '已读用户';
COMMENT ON COLUMN system_notice_read.read_time IS '已读时间';

CREATE UNIQUE INDEX IF NOT EXISTS uk_system_notice_read_live
    ON system_notice_read (notice_id, user_id, tenant_id)
    WHERE deleted = 0;
