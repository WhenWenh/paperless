package at.fhtw.swen.paperless.api.search;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchServiceImplTest {

    private final UUID ownerId = UUID.randomUUID();

    @Mock
    private DocumentSearchRepository repository;

    @InjectMocks
    private SearchServiceImpl searchService;

    @Test
    void search_shouldPassOwnerAndQueryToRepository() {
        when(repository.searchFuzzyByOwner(ownerId, "Helo")).thenReturn(List.of());

        searchService.search("Helo", ownerId);

        verify(repository).searchFuzzyByOwner(ownerId, "Helo");
    }

    @Test
    void search_shouldMapHitsToDocumentIdsInOrder() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(repository.searchFuzzyByOwner(ownerId, "hello"))
                .thenReturn(List.of(hit(first), hit(second)));

        List<UUID> result = searchService.search("hello", ownerId);

        assertThat(result).containsExactly(first, second);
    }

    @Test
    void search_shouldReturnEmptyListWhenNothingFound() {
        when(repository.searchFuzzyByOwner(ownerId, "banana")).thenReturn(List.of());

        assertThat(searchService.search("banana", ownerId)).isEmpty();
    }

    private static DocumentSearchIndex hit(UUID documentId) {
        DocumentSearchIndex index = new DocumentSearchIndex();
        index.setDocumentId(documentId);
        return index;
    }
}
