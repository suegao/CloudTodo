-- 双 ID 规范建库脚本；不使用物理外键。
create table users (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  email varchar(255) not null,
  password_hash varchar(255) not null,
  display_name varchar(255),
  primary key (id)
);
comment on table users is 'users 业务表';
comment on column users.id is '内部雪花主键';
comment on column users.external_id is '对外UUID';
comment on column users.del is '软删除标记';
comment on column users.status is '状态标记';
comment on column users.create_time is '创建时间';
comment on column users.create_by is '创建人';
comment on column users.create_by_name is '创建人名称';
comment on column users.update_time is '修改时间';
comment on column users.update_by is '修改人';
comment on column users.update_by_name is '修改人名称';
comment on column users.tenant_id is '租户';
comment on column users.email is '邮箱';
comment on column users.password_hash is '密码哈希';
comment on column users.display_name is '昵称';
create unique index ux_users_external_id on users (external_id);
create unique index users_ux01 on users (email);
create table todo_folders (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  user_id bigint not null,
  name varchar(128) not null,
  sort_order double,
  primary key (id)
);
comment on table todo_folders is 'todo_folders 业务表';
comment on column todo_folders.id is '内部雪花主键';
comment on column todo_folders.external_id is '对外UUID';
comment on column todo_folders.del is '软删除标记';
comment on column todo_folders.status is '状态标记';
comment on column todo_folders.create_time is '创建时间';
comment on column todo_folders.create_by is '创建人';
comment on column todo_folders.create_by_name is '创建人名称';
comment on column todo_folders.update_time is '修改时间';
comment on column todo_folders.update_by is '修改人';
comment on column todo_folders.update_by_name is '修改人名称';
comment on column todo_folders.tenant_id is '租户';
comment on column todo_folders.user_id is '用户内部ID';
comment on column todo_folders.name is '分组名称';
comment on column todo_folders.sort_order is '排序';
create unique index ux_todo_folders_external_id on todo_folders (external_id);
create index idx_todo_folders_idx01 on todo_folders (user_id, update_time);
create table todo_lists (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  user_id bigint not null,
  folder_id bigint,
  name varchar(128) not null,
  color varchar(16),
  icon varchar(32),
  primary key (id)
);
comment on table todo_lists is 'todo_lists 业务表';
comment on column todo_lists.id is '内部雪花主键';
comment on column todo_lists.external_id is '对外UUID';
comment on column todo_lists.del is '软删除标记';
comment on column todo_lists.status is '状态标记';
comment on column todo_lists.create_time is '创建时间';
comment on column todo_lists.create_by is '创建人';
comment on column todo_lists.create_by_name is '创建人名称';
comment on column todo_lists.update_time is '修改时间';
comment on column todo_lists.update_by is '修改人';
comment on column todo_lists.update_by_name is '修改人名称';
comment on column todo_lists.tenant_id is '租户';
comment on column todo_lists.user_id is '用户内部ID';
comment on column todo_lists.folder_id is '分组内部ID';
comment on column todo_lists.name is '清单名称';
comment on column todo_lists.color is '主题色';
comment on column todo_lists.icon is '图标';
create unique index ux_todo_lists_external_id on todo_lists (external_id);
create index idx_todo_lists_idx01 on todo_lists (user_id, update_time);
create table tags (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  user_id bigint not null,
  name varchar(64) not null,
  primary key (id)
);
comment on table tags is 'tags 业务表';
comment on column tags.id is '内部雪花主键';
comment on column tags.external_id is '对外UUID';
comment on column tags.del is '软删除标记';
comment on column tags.status is '状态标记';
comment on column tags.create_time is '创建时间';
comment on column tags.create_by is '创建人';
comment on column tags.create_by_name is '创建人名称';
comment on column tags.update_time is '修改时间';
comment on column tags.update_by is '修改人';
comment on column tags.update_by_name is '修改人名称';
comment on column tags.tenant_id is '租户';
comment on column tags.user_id is '用户内部ID';
comment on column tags.name is '标签名称';
create unique index ux_tags_external_id on tags (external_id);
create index idx_tags_idx01 on tags (user_id, update_time);
create table todo_tasks (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  user_id bigint not null,
  list_id bigint,
  title varchar(255) not null,
  notes varchar(4000),
  due_date date,
  due_time time,
  due_end_time time,
  reminder_at timestamp,
  important boolean default false not null,
  priority varchar(16) default 'NONE' not null,
  my_day_date date,
  completed boolean default false not null,
  completed_at timestamp,
  repeat_type varchar(16) default 'NONE' not null,
  repeat_interval integer default 1 not null,
  repeat_weekdays varchar(32),
  repeat_day_of_month integer,
  repeat_until date,
  repeat_count integer,
  repeat_occurrence integer default 1 not null,
  repeat_source_id bigint,
  purged boolean default false not null,
  sort_order double,
  primary key (id)
);
comment on table todo_tasks is 'todo_tasks 业务表';
comment on column todo_tasks.id is '内部雪花主键';
comment on column todo_tasks.external_id is '对外UUID';
comment on column todo_tasks.del is '软删除标记';
comment on column todo_tasks.status is '状态标记';
comment on column todo_tasks.create_time is '创建时间';
comment on column todo_tasks.create_by is '创建人';
comment on column todo_tasks.create_by_name is '创建人名称';
comment on column todo_tasks.update_time is '修改时间';
comment on column todo_tasks.update_by is '修改人';
comment on column todo_tasks.update_by_name is '修改人名称';
comment on column todo_tasks.tenant_id is '租户';
comment on column todo_tasks.user_id is '用户内部ID';
comment on column todo_tasks.list_id is '清单内部ID';
comment on column todo_tasks.title is '标题';
comment on column todo_tasks.notes is '备注';
comment on column todo_tasks.due_date is '截止日期';
comment on column todo_tasks.due_time is '开始时刻';
comment on column todo_tasks.due_end_time is '结束时刻';
comment on column todo_tasks.reminder_at is '提醒时间';
comment on column todo_tasks.important is '重要标记';
comment on column todo_tasks.priority is '优先级';
comment on column todo_tasks.my_day_date is '我的一天日期';
comment on column todo_tasks.completed is '完成标记';
comment on column todo_tasks.completed_at is '完成时间';
comment on column todo_tasks.repeat_type is '重复类型';
comment on column todo_tasks.repeat_interval is '重复间隔';
comment on column todo_tasks.repeat_weekdays is '重复星期';
comment on column todo_tasks.repeat_day_of_month is '重复日';
comment on column todo_tasks.repeat_until is '重复结束日期';
comment on column todo_tasks.repeat_count is '重复次数';
comment on column todo_tasks.repeat_occurrence is '出现序号';
comment on column todo_tasks.repeat_source_id is '来源任务内部ID';
comment on column todo_tasks.purged is '彻底清除标记';
comment on column todo_tasks.sort_order is '排序';
create unique index ux_todo_tasks_external_id on todo_tasks (external_id);
create index idx_todo_tasks_idx01 on todo_tasks (user_id, update_time);
create index idx_todo_tasks_idx02 on todo_tasks (user_id, completed);
create index idx_todo_tasks_idx03 on todo_tasks (user_id, priority);
create unique index todo_tasks_ux01 on todo_tasks (repeat_source_id);
create table task_steps (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  task_id bigint not null,
  title varchar(255) not null,
  completed boolean default false not null,
  sort_order double,
  primary key (id)
);
comment on table task_steps is 'task_steps 业务表';
comment on column task_steps.id is '内部雪花主键';
comment on column task_steps.external_id is '对外UUID';
comment on column task_steps.del is '软删除标记';
comment on column task_steps.status is '状态标记';
comment on column task_steps.create_time is '创建时间';
comment on column task_steps.create_by is '创建人';
comment on column task_steps.create_by_name is '创建人名称';
comment on column task_steps.update_time is '修改时间';
comment on column task_steps.update_by is '修改人';
comment on column task_steps.update_by_name is '修改人名称';
comment on column task_steps.tenant_id is '租户';
comment on column task_steps.task_id is '任务内部ID';
comment on column task_steps.title is '步骤标题';
comment on column task_steps.completed is '完成标记';
comment on column task_steps.sort_order is '排序';
create unique index ux_task_steps_external_id on task_steps (external_id);
create index idx_task_steps_idx01 on task_steps (task_id, update_time);
create table attachments (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  task_id bigint not null,
  user_id bigint not null,
  original_name varchar(255) not null,
  content_type varchar(128),
  size bigint default 0 not null,
  storage_type varchar(16) not null,
  storage_key varchar(512) not null,
  primary key (id)
);
comment on table attachments is 'attachments 业务表';
comment on column attachments.id is '内部雪花主键';
comment on column attachments.external_id is '对外UUID';
comment on column attachments.del is '软删除标记';
comment on column attachments.status is '状态标记';
comment on column attachments.create_time is '创建时间';
comment on column attachments.create_by is '创建人';
comment on column attachments.create_by_name is '创建人名称';
comment on column attachments.update_time is '修改时间';
comment on column attachments.update_by is '修改人';
comment on column attachments.update_by_name is '修改人名称';
comment on column attachments.tenant_id is '租户';
comment on column attachments.task_id is '任务内部ID';
comment on column attachments.user_id is '用户内部ID';
comment on column attachments.original_name is '原始文件名';
comment on column attachments.content_type is 'MIME类型';
comment on column attachments.size is '文件大小';
comment on column attachments.storage_type is '存储类型';
comment on column attachments.storage_key is '存储键';
create unique index ux_attachments_external_id on attachments (external_id);
create index idx_attachments_idx01 on attachments (task_id, del);
create index idx_attachments_idx02 on attachments (user_id, update_time);
create table api_keys (
  id bigint not null,
  external_id varchar(50) not null,
  del boolean default false not null,
  status boolean default true not null,
  create_time timestamp not null,
  create_by varchar(50) not null,
  create_by_name varchar(50) not null,
  update_time timestamp not null,
  update_by varchar(50),
  update_by_name varchar(50),
  tenant_id varchar(50),
  user_id bigint not null,
  name varchar(128) not null,
  key_hash varchar(64) not null,
  key_prefix varchar(16) not null,
  last_used_at timestamp,
  primary key (id)
);
comment on table api_keys is 'api_keys 业务表';
comment on column api_keys.id is '内部雪花主键';
comment on column api_keys.external_id is '对外UUID';
comment on column api_keys.del is '软删除标记';
comment on column api_keys.status is '状态标记';
comment on column api_keys.create_time is '创建时间';
comment on column api_keys.create_by is '创建人';
comment on column api_keys.create_by_name is '创建人名称';
comment on column api_keys.update_time is '修改时间';
comment on column api_keys.update_by is '修改人';
comment on column api_keys.update_by_name is '修改人名称';
comment on column api_keys.tenant_id is '租户';
comment on column api_keys.user_id is '用户内部ID';
comment on column api_keys.name is '名称';
comment on column api_keys.key_hash is '密钥哈希';
comment on column api_keys.key_prefix is '密钥前缀';
comment on column api_keys.last_used_at is '最近使用时间';
create unique index ux_api_keys_external_id on api_keys (external_id);
create unique index api_keys_ux01 on api_keys (key_hash);
create index idx_api_keys_idx01 on api_keys (user_id);
create table todo_task_tag_rel (task_id bigint not null, tag_id bigint not null, primary key (task_id, tag_id));
comment on table todo_task_tag_rel is '任务标签关联表';
comment on column todo_task_tag_rel.task_id is '任务内部ID';
comment on column todo_task_tag_rel.tag_id is '标签内部ID';
create index idx_todo_task_tag_rel_tag on todo_task_tag_rel (tag_id);
