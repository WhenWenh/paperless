package at.fhtw.swen.paperless.genai.messaging;

import at.fhtw.swen.paperless.share.QueueNames;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitConfigTest {

    private final RabbitConfig config = new RabbitConfig();

    @Test
    void ocrCompletedQueue_shouldDeadLetterRejectedMessagesToDlq() {
        Queue queue = config.ocrCompletedQueue();

        assertThat(queue.getName()).isEqualTo("document.ocr.completed");
        assertThat(queue.isDurable()).isTrue();
        assertThat(queue.getArguments())
                .containsEntry("x-dead-letter-exchange", "")
                .containsEntry("x-dead-letter-routing-key",
                        QueueNames.OCR_COMPLETED_DEAD_LETTER_QUEUE);
    }

    @Test
    void deadLetterQueue_shouldBeDurableWithoutDeadLetteringItself() {
        Queue queue = config.ocrCompletedDeadLetterQueue();

        assertThat(queue.getName()).isEqualTo(QueueNames.OCR_COMPLETED_DEAD_LETTER_QUEUE);
        assertThat(queue.isDurable()).isTrue();
        assertThat(queue.getArguments()).doesNotContainKey("x-dead-letter-exchange");
    }

    @Test
    void summaryGeneratedQueue_shouldBeDurable() {
        Queue queue = config.summaryGeneratedQueue();

        assertThat(queue.getName()).isEqualTo(QueueNames.SUMMARY_GENERATED_QUEUE);
        assertThat(queue.isDurable()).isTrue();
    }

    @Test
    void messageConverter_shouldBeProvided() {
        assertThat(config.jacksonJsonMessageConverter()).isNotNull();
    }
}
