-- 后台敏感操作审计流水（MySQL）；仅追加不修改，用于退款/补单/调权/封禁/吊销等动作留痕。

create table admin_audit_logs (
  id bigint not null,
  external_id varchar(50) not null,
  del tinyint(1) default 0 not null,
  status tinyint(1) default 1 not null,
  create_time datetime not null,
  create_by varchar(50) not null,
  create_by_name varchar(128) not null,
  update_time datetime not null,
  update_by varchar(50),
  update_by_name varchar(128),
  tenant_id varchar(50),
  actor_type varchar(16) not null,
  actor_id varchar(50),
  actor_name varchar(128),
  audit_action varchar(64) not null,
  target_type varchar(32),
  target_id varchar(64),
  detail varchar(1024),
  client_ip varchar(64),
  primary key (id)
);
create unique index ux_admin_audit_logs_external_id on admin_audit_logs (external_id);
create index idx_audit_logs_target on admin_audit_logs (target_type, target_id);
create index idx_audit_logs_create_time on admin_audit_logs (create_time);
