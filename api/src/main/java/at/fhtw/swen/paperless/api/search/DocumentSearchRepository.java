package at.fhtw.swen.paperless.api.search;

import org.springframework.data.elasticsearch.annotations.Query;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

import java.util.List;
import java.util.UUID;

public interface DocumentSearchRepository
        extends ElasticsearchRepository<DocumentSearchIndex, UUID> {

    @Query("""
            {
              "bool": {
                "filter": [ { "term": { "ownerId": "?0" } } ],
                "must": [
                  { "match": { "content": { "query": "?1", "fuzziness": "AUTO" } } }
                ]
              }
            }
            """)
    List<DocumentSearchIndex> searchFuzzyByOwner(
            UUID ownerId,
            String content
    );
}