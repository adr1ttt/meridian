package dev.meridian.common.messaging;

import dev.meridian.common.contracts.Message;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

public class MessageCodec {

    private final JsonMapper json;

    public MessageCodec(JsonMapper json) {
        this.json = json;
    }

    public String encode(Envelope<? extends Message> envelope) {
        // Jackson only writes the "type" field when it is told the sealed interface, not the record.
        Class<?> family = envelope.payload().getClass().getInterfaces()[0];
        return json.writerFor(envelopeOf(family)).writeValueAsString(envelope);
    }

    public <T extends Message> Envelope<T> decode(String body, Class<T> family) {
        Envelope<T> envelope = json.readValue(body, envelopeOf(family));
        if (envelope.id() == null || envelope.payload() == null) {
            throw new IllegalArgumentException("Message has no id or payload");
        }
        return envelope;
    }

    private JavaType envelopeOf(Class<?> family) {
        return json.getTypeFactory().constructParametricType(Envelope.class, family);
    }
}
