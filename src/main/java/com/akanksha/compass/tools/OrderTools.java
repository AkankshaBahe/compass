package com.akanksha.compass.tools;

import com.akanksha.compass.ai.ToolCallLog;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * The functions the model is allowed to call.
 *
 * Spring AI turns these into tool definitions from the annotations, the model
 * asks for one by name, and Spring AI executes it and feeds the result back into
 * the conversation. Every call is also written to {@link ToolCallLog} so the UI
 * can show what actually ran.
 */
@Component
public class OrderTools {

    private record Order(String status, String detail) {
    }

    private static final Map<String, Order> ORDERS = Map.of(
            "4471", new Order("shipped", "left the warehouse on 15 December and is due on 18 December"),
            "1002", new Order("delivered", "delivered on 9 December and signed for at the door"),
            "8890", new Order("packing", "still being packed and will ship within two working days"));

    private final ToolCallLog log;

    public OrderTools(ToolCallLog log) {
        this.log = log;
    }

    @Tool(description = "Look up the delivery status of an order using its order number")
    public String orderStatus(String orderId) {
        Order order = ORDERS.get(orderId);
        String result = order == null
                ? "no order found with number " + orderId
                : "order " + orderId + " is " + order.status() + ": it " + order.detail();
        log.record("orderStatus", "orderId=" + orderId, result);
        return result;
    }

    @Tool(description = "Open a support ticket for an order that has a problem, with the reason")
    public String escalate(String orderId, String reason) {
        String result = "ticket opened for order " + orderId + " with the reason: " + reason;
        log.record("escalate", "orderId=" + orderId + ", reason=" + reason, result);
        return result;
    }
}
