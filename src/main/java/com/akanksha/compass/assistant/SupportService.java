package com.akanksha.compass.assistant;

import com.akanksha.compass.ai.ToolCallLog;
import com.akanksha.compass.tools.OrderTools;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

/**
 * One question in, one grounded answer out.
 *
 * The steps are deliberately explicit rather than hidden behind an advisor, so
 * the flow is easy to follow and easy to talk about:
 *
 * <ol>
 *   <li>retrieve the closest passages from the vector store;</li>
 *   <li>build the prompt: earlier turns from chat memory, then the question with
 *       the retrieved context in front of it;</li>
 *   <li>call the model with the tools declared in the options;</li>
 *   <li>while the model asks for a tool, let Spring AI's tool calling manager run
 *       it, append the result to the conversation and ask again;</li>
 *   <li>store the question and the answer in chat memory and return both to the
 *       caller with the sources and the tool calls that actually ran.</li>
 * </ol>
 */
@Service
public class SupportService {

    private static final int MAX_TOOL_ROUNDS = 3;

    private final ChatModel chatModel;
    private final VectorStore vectorStore;
    private final ChatMemory chatMemory;
    private final ToolCallLog toolCallLog;
    private final ToolCallingManager toolCallingManager;
    private final ToolCallingChatOptions chatOptions;

    public SupportService(
            ChatModel chatModel,
            VectorStore vectorStore,
            ChatMemory chatMemory,
            ToolCallLog toolCallLog,
            OrderTools orderTools) {
        this.chatModel = chatModel;
        this.vectorStore = vectorStore;
        this.chatMemory = chatMemory;
        this.toolCallLog = toolCallLog;
        this.toolCallingManager = ToolCallingManager.builder().build();
        this.chatOptions = ToolCallingChatOptions.builder()
                .toolCallbacks(MethodToolCallbackProvider.builder().toolObjects(orderTools).build().getToolCallbacks())
                .build();
    }

    public SupportAnswer ask(String conversationId, String question) {
        toolCallLog.clear();

        List<Document> documents = vectorStore.similaritySearch(
                SearchRequest.builder().query(question).topK(3).build());

        List<SupportAnswer.Source> sources = new ArrayList<>();
        StringBuilder context = new StringBuilder();
        for (int index = 0; index < documents.size(); index++) {
            Document document = documents.get(index);
            String title = String.valueOf(document.getMetadata().getOrDefault("title", "knowledge"));
            context.append('[').append(index + 1).append("] ").append(title).append('\n')
                    .append(document.getText()).append("\n\n");
            sources.add(new SupportAnswer.Source(
                    index + 1,
                    title,
                    document.getText().strip(),
                    document.getScore() == null ? 0.0 : Math.round(document.getScore() * 1000) / 1000.0));
        }

        String promptText = "CONTEXT:\n" + (context.isEmpty() ? "(nothing found)\n\n" : context)
                + "QUESTION: " + question;

        UserMessage userMessage = new UserMessage(promptText);
        List<Message> messages = new ArrayList<>(chatMemory.get(conversationId));
        messages.add(userMessage);

        Prompt prompt = new Prompt(messages, chatOptions);
        ChatResponse response = chatModel.call(prompt);

        int rounds = 0;
        while (response.hasToolCalls() && rounds++ < MAX_TOOL_ROUNDS) {
            ToolExecutionResult execution = toolCallingManager.executeToolCalls(prompt, response);
            prompt = new Prompt(execution.conversationHistory(), chatOptions);
            response = chatModel.call(prompt);
        }

        String reply = response.getResult().getOutput().getText();
        chatMemory.add(conversationId, List.of(userMessage, new AssistantMessage(reply)));

        return new SupportAnswer(reply, sources, toolCallLog.entries(), engine());
    }

    public List<Message> history(String conversationId) {
        return chatMemory.get(conversationId);
    }

    private String engine() {
        return "spring-ai pipeline with a deterministic chat model";
    }
}
