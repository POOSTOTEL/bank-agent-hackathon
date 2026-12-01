-- The part of infra/postgres/init/01-roles-and-schemas.sql this service relies on.
CREATE EXTENSION vector SCHEMA public;
CREATE EXTENSION pg_trgm SCHEMA public;

CREATE ROLE retrieval LOGIN PASSWORD 'retrieval';
CREATE SCHEMA retrieval AUTHORIZATION retrieval;
ALTER ROLE retrieval SET search_path = retrieval, public;
