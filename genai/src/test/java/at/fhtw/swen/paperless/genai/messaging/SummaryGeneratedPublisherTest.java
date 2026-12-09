package at.fhtw.swen.paperless.genai.messaging;

import at.fhtw.swen.paperless.share.QueueNames;
import at.fhtw.swen.paperless.share.messaging.SummaryGeneratedMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class SummaryGeneratedPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void publish_shouldSendMessageUnchangedToSummaryQueue() {
        SummaryGeneratedMessage message =
                new SummaryGeneratedMessage(UUID.randomUUID(), "A summary");

        new SummaryGeneratedPublisher(rabbitTemplate).publish(message);

        verify(rabbitTemplate).convertAndSend(
                QueueNames.SUMMARY_GENERATED_QUEUE, (Object) message);
        verifyNoMoreInteractions(rabbitTemplate);
    }
}
