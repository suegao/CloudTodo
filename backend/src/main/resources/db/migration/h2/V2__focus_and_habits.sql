create table habits (
   id bigint not null,
   external_id varchar(50) not null,
   del boolean default false not null,
   status boolean default true not null,
   create_time timestamp not null,
   create_by varchar(50) not null,
   create_by_name varchar(128) not null,
   update_time timestamp not null,
   update_by varchar(50),
   update_by_name varchar(128),
   tenant_id varchar(50),
   user_id bigint not null,
   name varchar(128) not null,
   icon varchar(32),
   color varchar(16),
   archived boolean default false not null,
   primary key (id)
);
create unique index ux_habits_external_id on habits (external_id);
create index idx_habit_idx01 on habits (user_id, update_time);
create index idx_habit_idx02 on habits (user_id, archived);

create table habit_checkins (
   id bigint not null,
   external_id varchar(50) not null,
   del boolean default false not null,
   status boolean default true not null,
   create_time timestamp not null,
   create_by varchar(50) not null,
   create_by_name varchar(128) not null,
   update_time timestamp not null,
   update_by varchar(50),
   update_by_name varchar(128),
   tenant_id varchar(50),
   user_id bigint not null,
   habit_id bigint not null,
   checkin_date date not null,
   completed boolean default false not null,
   checked_at timestamp,
   primary key (id)
);
create unique index ux_habit_checkins_external_id on habit_checkins (external_id);
create unique index uk_habit_checkins_habit_date on habit_checkins (habit_id, checkin_date);
create index idx_habit_checkin_idx01 on habit_checkins (user_id, update_time);
create index idx_habit_checkin_idx02 on habit_checkins (habit_id, checkin_date);

create table focus_sessions (
   id bigint not null,
   external_id varchar(50) not null,
   del boolean default false not null,
   status boolean default true not null,
   create_time timestamp not null,
   create_by varchar(50) not null,
   create_by_name varchar(128) not null,
   update_time timestamp not null,
   update_by varchar(50),
   update_by_name varchar(128),
   tenant_id varchar(50),
   user_id bigint not null,
   task_id bigint,
   task_title varchar(255) not null,
   focus_date date not null,
   started_at timestamp not null,
   ended_at timestamp not null,
   planned_duration_seconds integer not null,
   actual_duration_seconds integer not null,
   focus_status varchar(16) not null,
   primary key (id)
);
create unique index ux_focus_sessions_external_id on focus_sessions (external_id);
create index idx_focus_session_idx01 on focus_sessions (user_id, update_time);
create index idx_focus_session_idx02 on focus_sessions (user_id, focus_date);
create index idx_focus_session_idx03 on focus_sessions (task_id);
