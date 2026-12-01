-- The vector and pg_trgm extensions live in the public schema and are installed when the database is created.

CREATE TABLE glossary_term (
    id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    term      text NOT NULL,
    -- The term in lower case with "ё" written as "е": the identity of a term within its language.
    term_key  text NOT NULL,
    canonical text NOT NULL,
    category  text NOT NULL,
    language  text NOT NULL,
    CONSTRAINT glossary_term_key_unique UNIQUE (language, term_key)
);

-- One row is one account of a counterparty: an entry of the client's directory or a recipient seen only in payments.
CREATE TABLE counterparty_entry (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_id          bigint NOT NULL,
    counterparty_id    text,
    source_document_id bigint,
    name               text NOT NULL,
    normalized_name    text NOT NULL,
    unp                text NOT NULL,
    account            text NOT NULL,
    bank_name          text,
    bank_bic           text,
    embedding          vector(1024),
    CONSTRAINT counterparty_entry_origin CHECK ((counterparty_id IS NULL) <> (source_document_id IS NULL)),
    CONSTRAINT counterparty_entry_account_unique UNIQUE (client_id, unp, account)
);

CREATE INDEX counterparty_entry_account_idx ON counterparty_entry (client_id, account);
CREATE INDEX counterparty_entry_name_trgm_idx ON counterparty_entry USING gin (normalized_name gin_trgm_ops);
CREATE INDEX counterparty_entry_embedding_idx ON counterparty_entry USING hnsw (embedding vector_cosine_ops);

-- When the index of a client was last rebuilt; a client with an empty directory has a row here and no entries.
CREATE TABLE counterparty_index_state (
    client_id    bigint PRIMARY KEY,
    refreshed_at timestamptz NOT NULL,
    entries      integer NOT NULL,
    -- false while some entries have no embedding because llm-service was unavailable during the refresh
    embedded     boolean NOT NULL
);
