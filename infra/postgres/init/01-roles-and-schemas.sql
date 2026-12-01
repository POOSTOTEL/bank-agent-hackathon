-- Runs once, on an empty data directory, in the database named by POSTGRES_DB.
-- Passwords are read from the container environment so that none is stored in the repository.

\getenv facade_password FACADE_DB_PASSWORD
\getenv agent_password AGENT_DB_PASSWORD
\getenv payment_password PAYMENT_DB_PASSWORD
\getenv retrieval_password RETRIEVAL_DB_PASSWORD
\getenv audit_password AUDIT_DB_PASSWORD
\getenv grafana_reader_password GRAFANA_READER_DB_PASSWORD

CREATE EXTENSION vector SCHEMA public;
CREATE EXTENSION pg_trgm SCHEMA public;

-- One schema per service, owned by the role of the same name: the role runs its own Flyway migrations
-- and has no access to the schemas of other services.

CREATE ROLE facade LOGIN PASSWORD :'facade_password';
CREATE SCHEMA facade AUTHORIZATION facade;
ALTER ROLE facade SET search_path = facade, public;

CREATE ROLE agent LOGIN PASSWORD :'agent_password';
CREATE SCHEMA agent AUTHORIZATION agent;
ALTER ROLE agent SET search_path = agent, public;

CREATE ROLE payment LOGIN PASSWORD :'payment_password';
CREATE SCHEMA payment AUTHORIZATION payment;
ALTER ROLE payment SET search_path = payment, public;

CREATE ROLE retrieval LOGIN PASSWORD :'retrieval_password';
CREATE SCHEMA retrieval AUTHORIZATION retrieval;
ALTER ROLE retrieval SET search_path = retrieval, public;

CREATE ROLE audit LOGIN PASSWORD :'audit_password';
CREATE SCHEMA audit AUTHORIZATION audit;
ALTER ROLE audit SET search_path = audit, public;

-- Grafana reads the audit journal. The tables do not exist yet: audit-service creates them later,
-- so read access is granted through the default privileges of the owning role.
CREATE ROLE grafana_reader LOGIN PASSWORD :'grafana_reader_password';
GRANT USAGE ON SCHEMA audit TO grafana_reader;
ALTER DEFAULT PRIVILEGES FOR ROLE audit IN SCHEMA audit GRANT SELECT ON TABLES TO grafana_reader;
