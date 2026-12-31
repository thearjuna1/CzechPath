package com.czechpath.tutor;

import com.czechpath.tutor.TutorDtos.OllamaMessage;
import com.czechpath.tutor.TutorDtos.OllamaRequest;
import com.czechpath.tutor.TutorDtos.OllamaResponse;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class OllamaTutorClient {
    private final RestClient restClient;
    private final String model;

    public OllamaTutorClient(
            RestClient.Builder builder,
            @Value("${czechpath.tutor.base-url:http://localhost:11434}") String baseUrl,
            @Value("${czechpath.tutor.model:}") String model) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.model = model.trim();
    }

    /** False until the site operator names a model; learners are then told the tutor is off. */
    public boolean configured() {
        return !model.isBlank();
    }

    /**
     * Asks for one reply in the given JSON shape. Returns null if the model ran out of room,
     * so that a cut-off answer is never mistaken for a whole one.
     */
    public String reply(List<OllamaMessage> messages, Object format, int maxTokens, double temperature) {
        if (model.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The local AI tutor model is not configured.");
        }
        try {
            OllamaResponse response = restClient.post()
                    .uri("/api/chat")
                    .body(new OllamaRequest(model, messages, false,
                            Map.of("temperature", temperature, "num_predict", maxTokens, "num_ctx", 4096), format))
                    .retrieve()
                    .body(OllamaResponse.class);
            if (response == null || response.message() == null
                    || response.message().content() == null
                    || response.message().content().isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "The local AI tutor returned an empty response.");
            }
            if ("length".equals(response.doneReason())) {
                return null;
            }
            return response.message().content().trim();
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The local AI tutor is unavailable. Check that the configured model service is running.");
        }
    }
}
