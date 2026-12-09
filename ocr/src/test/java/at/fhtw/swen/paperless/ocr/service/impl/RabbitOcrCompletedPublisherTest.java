package at.fhtw.swen.paperless.ocr.service.impl;

import at.fhtw.swen.paperless.share.QueueNames;
import at.fhtw.swen.paperless.share.messaging.OcrCompletedMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class RabbitOcrCompletedPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void publish_shouldSendMessageUnchangedToOcrCompletedQueue() {
        OcrCompletedMessage message = new OcrCompletedMessage(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Title", "file.pdf", null, "application/pdf", "Hello World");

        new RabbitOcrCompletedPublisher(rabbitTemplate).publish(message);

        verify(rabbitTemplate).convertAndSend(
                QueueNames.OCR_COMPLETED_QUEUE, (Object) message);
        verifyNoMoreInteractions(rabbitTemplate);
    }
}
