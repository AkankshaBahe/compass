package com.akanksha.compass.ai;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * A ChatModel that answers deterministically, so the application runs with no
 * API key and no network.
 *
 * It is a real implementation of Spring AI's {@link ChatModel} interface, which
 * means the whole pipeline around it is the real thing: the memory advisor adds
 * earlier turns, the tool-calling manager executes the tool the model asks for
 * and calls the model again with the result, and the vector store supplies the
 * context. Only the "thinking" is replaced by rules:
 *
 * <ol>
 *   <li>If the question contains an order number, ask for the orderStatus tool.</li>
 *   <li>If a tool result is already in the conversation, answer from it.</li>
 *   <li>Otherwise answer from the CONTEXT block the service retrieved, quoting
 *       the best matching sentence, and say so when there is no context.</li>
 * </ol>
 *
 * Pointing this at a real model is a one-bean change; see the README.
 */
public class StubChatModel implements ChatModel {

    private static final Pattern ORDER = Pattern.compile("\\border\\D{0,6}(\\d{3,6})", Pattern.CASE_INSENSITIVE);
    private static final String CONTEXT_MARKER = "CONTEXT:";
    private static final String QUESTION_MARKER = "QUESTION:";

    @Override
    public ChatResponse call(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();
        String userText = lastUserText(messages);

        String toolResult = lastToolResult(messages);
        if (toolResult != null) {
            return text("According to the order system: " + toolResult
                    + " Is there anything else I can check for you?");
        }

        Matcher order = ORDER.matcher(userText);
        if (order.find()) {
            String orderId = order.group(1);
            AssistantMessage.ToolCall call = new AssistantMessage.ToolCall(
                    "call_" + orderId, "function", "orderStatus", "{\"orderId\":\"" + orderId + "\"}");
            AssistantMessage message = new AssistantMessage("", Map.of(), List.of(call));
            return new ChatResponse(List.of(new Generation(message)));
        }

        String context = extractContext(userText);
        if (context.isBlank()) {
            return text("I could not find anything about that in the knowledge base. "
                    + "I can help with orders, refunds, delivery times and account questions.");
        }
        return text("From the knowledge base: " + summarise(context));
    }

    private ChatResponse text(String content) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
    }

    private String lastUserText(List<Message> messages) {
        for (int index = messages.size() - 1; index >= 0; index--) {
            Message message = messages.get(index);
            if (message.getMessageType() == MessageType.USER) {
                return message.getText();
            }
        }
        return "";
    }

    private String lastToolResult(List<Message> messages) {
        for (int index = messages.size() - 1; index >= 0; index--) {
            Message message = messages.get(index);
            if (message instanceof ToolResponseMessage toolMessage && !toolMessage.getResponses().isEmpty()) {
                return toolMessage.getResponses().get(0).responseData();
            }
        }
        return null;
    }

    private String extractContext(String userText) {
        int start = userText.indexOf(CONTEXT_MARKER);
        int end = userText.indexOf(QUESTION_MARKER);
        if (start < 0) {
            return "";
        }
        String block = end > start ? userText.substring(start + CONTEXT_MARKER.length(), end) : userText.substring(start);
        return block.strip();
    }

    /** Two sentences of the best passage: what a careful human would quote. */
    private String summarise(String context) {
        // Drop the "[1] title" lines the service adds, then take the first real paragraph.
        String cleaned = context.replaceAll("(?m)^\\[\\d+]\\s.*$", "");
        String body = "";
        for (String paragraph : cleaned.split("\\n\\s*\\n")) {
            if (paragraph.strip().length() > 40) {
                body = paragraph.strip();
                break;
            }
        }
        if (body.isEmpty()) {
            body = cleaned.strip();
        }
        String flat = body.replaceAll("\\s+", " ").strip();
        String[] sentences = flat.split("(?<=[.!?])\\s+");
        StringBuilder answer = new StringBuilder();
        for (int index = 0; index < Math.min(2, sentences.length); index++) {
            if (!sentences[index].isBlank()) {
                answer.append(sentences[index].strip()).append(' ');
            }
        }
        return answer.toString().strip();
    }
}
