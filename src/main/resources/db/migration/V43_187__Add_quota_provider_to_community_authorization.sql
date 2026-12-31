alter table "community_authorization"
    add column if not exists quota_provider varchar not null default 'DASHBOARD',
    add column if not exists analysis_api_key varchar;
