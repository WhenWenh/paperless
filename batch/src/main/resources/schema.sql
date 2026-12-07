CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE IF NOT EXISTS document_access (
                                 id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                 document_id UUID NOT NULL,

                                 source VARCHAR(255) NOT NULL,
                                 event_id VARCHAR(255) NOT NULL,

                                 accessed_by VARCHAR(255),
                                 action VARCHAR(16) NOT NULL,
                                 accessed_at TIMESTAMP WITH TIME ZONE NOT NULL,
                                 imported_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                 CONSTRAINT fk_document_access_document
                                     FOREIGN KEY (document_id)
                                         REFERENCES documents(id)
                                         ON DELETE CASCADE,
                                 CONSTRAINT uq_document_access_event UNIQUE (source, event_id),
                                 CONSTRAINT chk_document_access_action CHECK (action IN ('VIEW', 'DOWNLOAD'))
);

CREATE INDEX IF NOT EXISTS idx_document_access_document_id ON document_access(document_id);
