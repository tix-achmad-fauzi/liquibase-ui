--liquibase formatted sql

--changeset demo:third
SELECT 3;
--rollback SELECT -3;
