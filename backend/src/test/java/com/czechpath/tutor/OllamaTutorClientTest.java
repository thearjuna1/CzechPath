package com.czechpath.tutor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.czechpath.tutor.TutorDtos.OllamaMessage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class OllamaTutorClientTest {
    @Test
    void sendsPrivateConversationToConfiguredLocalModelAndReturnsItsReply() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OllamaTutorClient client = new OllamaTutorClient(builder, "http://localhost:11434", "local-model");
        server.expect(requestTo("http://localhost:11434/api/chat"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"model":"local-model","messages":[{"role":"user","content":"Děkuji"}],"stream":false}
                        """))
                .andRespond(withSuccess("""
                        {"message":{"role":"assistant","content":"Děkuji means thank you."}}
                        """, MediaType.APPLICATION_JSON));

        assertEquals("Děkuji means thank you.",
                client.reply(List.of(new OllamaMessage("user", "Děkuji")), null, 100, 0.0));
        server.verify();
    }

    @Test
    void refusesToCallTheModelWhenNoModelIsConfigured() {
        OllamaTutorClient client = new OllamaTutorClient(RestClient.builder(),
                "http://localhost:11434", "");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> client.reply(List.of(new OllamaMessage("user", "Ahoj")), null, 100, 0.0));

        assertEquals(503, exception.getStatusCode().value());
    }

    @Test
    void reportsUnavailableEndpointInsteadOfReturningPlaceholderText() {
        OllamaTutorClient client = new OllamaTutorClient(RestClient.builder(),
                "http://127.0.0.1:1", "configured-model");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> client.reply(List.of(new OllamaMessage("user", "Ahoj")), null, 100, 0.0));

        assertEquals(503, exception.getStatusCode().value());
        assertEquals("The local AI tutor is unavailable. Check that the configured model service is running.",
                exception.getReason());
    }
}
