CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE tags (
                      id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                      name VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE documents (
                           id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    -- Keycloak user ID (JWT "sub" claim)
                           owner_id UUID NOT NULL,

                           title VARCHAR(255) NOT NULL,
                           original_filename VARCHAR(512) NOT NULL,
                           content_type VARCHAR(127) NOT NULL,
                           file_size BIGINT NOT NULL DEFAULT 0,
    -- Generated document summary (e.g. from GenAI processing)
                           summary TEXT,
    -- UUID used as filename in the storage backend
                           storage_uuid UUID UNIQUE,

                           created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                           updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                           tag_id UUID,

                           CONSTRAINT fk_document_tag
                               FOREIGN KEY (tag_id)
                                   REFERENCES tags(id)
);

CREATE INDEX idx_documents_owner_id ON documents(owner_id);
CREATE INDEX IF NOT EXISTS idx_documents_created_at ON documents(created_at);
CREATE INDEX IF NOT EXISTS idx_documents_tag_id ON documents(tag_id);

-- Demo document so the bundled batch sample files import on a fresh database.
INSERT INTO documents (id, owner_id, title, original_filename, content_type, file_size)
VALUES ('00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-0000000000aa',
        'Batch demo document', 'batch-demo.pdf', 'application/pdf', 1024)
ON CONFLICT (id) DO NOTHING;

-- Document accesses imported by the batch worker from external XML access logs.
CREATE TABLE document_access (
                                 id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                 document_id UUID NOT NULL,

    -- Reporting system and its event id; together they make an import idempotent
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
