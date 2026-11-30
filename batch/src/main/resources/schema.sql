CREATE TABLE IF NOT EXISTS access_logs (
    source      TEXT        NOT NULL,
    event_id    TEXT        NOT NULL,
    accessed_at TIMESTAMPTZ NOT NULL,
    document_id UUID        NOT NULL,
    action      TEXT        NOT NULL CHECK (action IN ('VIEW', 'DOWNLOAD')),
    PRIMARY KEY (source, event_id)
);
