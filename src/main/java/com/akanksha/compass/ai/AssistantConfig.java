package com.akanksha.compass.ai;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Wires Spring AI's pieces together.
 *
 * Two things are worth pointing at. The {@link ChatModel} here is a
 * deterministic stub, so the application needs no model key; every other part
 * (the memory advisor, the tool-calling manager, the vector store) is Spring AI's
 * real implementation. And the knowledge base is loaded from the classpath into
 * a {@link SimpleVectorStore}, which keeps the demo self-contained: no database,
 * no external service, rebuilt on every start.
 */
@Configuration
public class AssistantConfig {

    @Bean
    public EmbeddingModel embeddingModel() {
        return new HashingEmbeddingModel();
    }

    @Bean
    public ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(20)
                .build();
    }

    @Bean
    public ToolCallLog toolCallLog() {
        return new ToolCallLog();
    }

    @Bean
    public ChatModel chatModel() {
        return new StubChatModel();
    }

    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel) throws IOException {
        SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
        store.add(loadKnowledgeBase());
        return store;
    }

    private List<Document> loadKnowledgeBase() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:knowledge/*.md");
        List<Document> documents = new ArrayList<>();
        for (Resource resource : resources) {
            String text = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            String filename = resource.getFilename() == null ? "knowledge" : resource.getFilename();
            String title = filename.replace(".md", "").replace('-', ' ');
            documents.add(new Document(text, Map.of("title", title, "file", filename)));
        }
        return documents;
    }
}
