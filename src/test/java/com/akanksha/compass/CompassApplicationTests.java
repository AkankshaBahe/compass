package com.akanksha.compass;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.akanksha.compass.ai.HashingEmbeddingModel;
import com.akanksha.compass.assistant.SupportAnswer;
import com.akanksha.compass.assistant.SupportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CompassApplicationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SupportService supportService;

    @Test
    void healthReportsTheEngine() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void embeddingIsDeterministicAndNormalised() {
        HashingEmbeddingModel model = new HashingEmbeddingModel();
        float[] first = model.embedText("refunds take five to ten working days");
        float[] second = model.embedText("refunds take five to ten working days");
        float[] other = model.embedText("the warehouse is closed on Sunday");

        assertThat(first).isEqualTo(second);
        assertThat(first).isNotEqualTo(other);
        assertThat(first).hasSize(HashingEmbeddingModel.DIMENSIONS);
        double norm = 0;
        for (float value : first) {
            norm += value * value;
        }
        assertThat(Math.sqrt(norm)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void aRefundQuestionIsAnsweredFromTheRefundDocument() throws Exception {
        mvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"conversationId":"test-refund","message":"How long do refunds take?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[0].title").value("refunds"))
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("five to ten working days")));
    }

    @Test
    void anOrderQuestionRunsTheOrderTool() throws Exception {
        mvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"conversationId":"test-order","message":"Where is my order 4471?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolCalls[0].tool").value("orderStatus"))
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("shipped")));
    }

    @Test
    void theConversationIsRemembered() {
        SupportService service = supportService;
        service.ask("memory-test", "How long do refunds take?");
        SupportAnswer second = service.ask("memory-test", "And where is order 4471?");
        assertThat(second.toolCalls()).isNotEmpty();
        assertThat(service.history("memory-test")).hasSize(4);
    }

    @Test
    void blankMessageIsRejected() throws Exception {
        mvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"conversationId":"x","message":"  "}
                                """))
                .andExpect(status().isBadRequest());
    }
}
