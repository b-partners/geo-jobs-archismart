alter table "detection"
    add column if not exists analysis_consumer_id varchar;

alter table "city_json_request"
    add column if not exists analysis_consumer_id varchar;
