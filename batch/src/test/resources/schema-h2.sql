CREATE TABLE documents (
    id UUID PRIMARY KEY,
    title VARCHAR(255) NOT NULL
);

CREATE TABLE document_access (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL,
    source VARCHAR(255) NOT NULL,
    event_id VARCHAR(255) NOT NULL,
    accessed_by VARCHAR(255),
    action VARCHAR(16) NOT NULL,
    accessed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    imported_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_document_access_document FOREIGN KEY (document_id) REFERENCES documents(id),
    CONSTRAINT uq_document_access_event UNIQUE (source, event_id)
);
