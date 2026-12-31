-- The quota and the projects live in the dashboard: geo-jobs registers no project and checks no credit.
drop table if exists "dashboard_registration_failure";

alter table "community_authorization"
    drop column if exists quota_provider,
    drop column if exists analysis_api_key;
