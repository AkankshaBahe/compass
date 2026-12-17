package com.akanksha.compass.web;

import com.akanksha.compass.assistant.SupportAnswer;
import com.akanksha.compass.assistant.SupportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ChatController {

    public record ChatRequest(
            @NotBlank String conversationId,
            @NotBlank @Size(max = 500) String message) {
    }

    private final SupportService supportService;

    public ChatController(SupportService supportService) {
        this.supportService = supportService;
    }

    @PostMapping("/chat")
    public SupportAnswer chat(@Valid @RequestBody ChatRequest request) {
        return supportService.ask(request.conversationId(), request.message());
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "engine", "spring-ai with a deterministic chat model");
    }

    @GetMapping("/examples")
    public List<String> examples() {
        return List.of(
                "Where is my order 4471?",
                "How long do refunds take?",
                "Can I change my delivery address after dispatch?",
                "What are your support hours?");
    }
}
