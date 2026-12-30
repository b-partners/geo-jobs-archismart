alter table "community_authorization"
    add column if not exists analysis_consumer_id varchar;

create unique index if not exists community_authorization_analysis_consumer_id_uidx
    on "community_authorization" (analysis_consumer_id)
    where analysis_consumer_id is not null;
