-- 商业化 MVP 与独立管理后台建表脚本（H2）；不使用物理外键，复用 users.status 做用户封禁。

create table admin_users (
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
  username varchar(64) not null,
  password_hash varchar(255) not null,
  display_name varchar(128),
  role varchar(32) not null,
  last_login_at timestamp,
  primary key (id)
);
create unique index ux_admin_users_external_id on admin_users (external_id);
create unique index ux_admin_users_username on admin_users (username);

create table products (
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
  code varchar(64) not null,
  name varchar(128) not null,
  description varchar(512),
  product_type varchar(32) not null,
  price_cents bigint not null,
  duration_days integer,
  storage_quota_bytes bigint,
  enabled boolean default true not null,
  primary key (id)
);
create unique index ux_products_external_id on products (external_id);
create unique index ux_products_code on products (code);

create table orders (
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
  order_no varchar(64) not null,
  user_id varchar(50) not null,
  product_id varchar(50) not null,
  product_code_snapshot varchar(64) not null,
  amount_cents bigint not null,
  channel varchar(32) not null,
  channel_trade_no varchar(128),
  pay_status varchar(32) not null,
  paid_at timestamp,
  refunded_at timestamp,
  remark varchar(512),
  primary key (id)
);
create unique index ux_orders_external_id on orders (external_id);
create unique index ux_orders_order_no on orders (order_no);
create index idx_orders_user_id on orders (user_id, create_time);
create index idx_orders_pay_status on orders (pay_status, create_time);
create index idx_orders_channel_trade_no on orders (channel_trade_no);

create table user_entitlements (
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
  user_id varchar(50) not null,
  pro_lifetime boolean default false not null,
  pro_activated_at timestamp,
  cloud_expire_at timestamp,
  storage_quota_bytes bigint,
  primary key (id)
);
create unique index ux_user_entitlements_external_id on user_entitlements (external_id);
create unique index ux_user_entitlements_user_id on user_entitlements (user_id);

create table licenses (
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
  license_key varchar(64) not null,
  user_id varchar(50) not null,
  order_id varchar(50),
  license_status varchar(32) not null,
  bound_instance_id varchar(128),
  last_rebind_at timestamp,
  primary key (id)
);
create unique index ux_licenses_external_id on licenses (external_id);
create unique index ux_licenses_license_key on licenses (license_key);
create index idx_licenses_user_id on licenses (user_id);
create index idx_licenses_order_id on licenses (order_id);

create table redeem_codes (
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
  code varchar(64) not null,
  product_id varchar(50) not null,
  batch_no varchar(64) not null,
  redeem_status varchar(32) not null,
  used_by_user_id varchar(50),
  used_at timestamp,
  remark varchar(512),
  primary key (id)
);
create unique index ux_redeem_codes_external_id on redeem_codes (external_id);
create unique index ux_redeem_codes_code on redeem_codes (code);
create index idx_redeem_codes_batch_no on redeem_codes (batch_no);
create index idx_redeem_codes_status on redeem_codes (redeem_status);

-- 初始 SKU 种子数据（使用固定低位 ID 与 UUID）
insert into products (
  id, external_id, del, status, create_time, create_by, create_by_name,
  update_time, update_by, update_by_name, tenant_id,
  code, name, description, product_type, price_cents, duration_days, storage_quota_bytes, enabled
) values (
  1001, '00000000-0000-4000-8000-000000000001', false, true, CURRENT_TIMESTAMP, 'SYSTEM', 'SYSTEM',
  CURRENT_TIMESTAMP, 'SYSTEM', 'SYSTEM', null,
  'LIFETIME_PRO', 'CloudTodo Pro 永久买断版',
  '永久解锁 MCP 接入、API Key 管理，附带 1 个永久自部署 License 授权码。',
  'LICENSE', 9900, null, null, true
);

insert into products (
  id, external_id, del, status, create_time, create_by, create_by_name,
  update_time, update_by, update_by_name, tenant_id,
  code, name, description, product_type, price_cents, duration_days, storage_quota_bytes, enabled
) values (
  1002, '00000000-0000-4000-8000-000000000002', false, true, CURRENT_TIMESTAMP, 'SYSTEM', 'SYSTEM',
  CURRENT_TIMESTAMP, 'SYSTEM', 'SYSTEM', null,
  'CLOUD_1Y_5G', '官方云存储扩容 5GB（1 年）',
  '将官方云附件存储总额度扩容至 5GB，有效期 365 天，支持重复叠加延期。',
  'CLOUD_SUB', 4900, 365, 5368709120, true
);
