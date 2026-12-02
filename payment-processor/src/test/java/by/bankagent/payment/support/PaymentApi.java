package by.bankagent.payment.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** Calls the internal API of the service the way {@code chat-facade} and {@code agent-processor} do. */
public final class PaymentApi {

    public static final String OTP = "123456";

    private final MockMvc mockMvc;
    private final JsonMapper json;

    PaymentApi(MockMvc mockMvc, JsonMapper json) {
        this.mockMvc = mockMvc;
        this.json = json;
    }

    public ResultActions search(long clientId, PaymentSearchRequest request) throws Exception {
        return mockMvc.perform(asUser(clientId, post(PaymentProcessorApi.PAYMENT_SEARCH, clientId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)));
    }

    public ResultActions summarize(long clientId, PaymentSummaryRequest request) throws Exception {
        return mockMvc.perform(asUser(clientId, post(PaymentProcessorApi.PAYMENT_SUMMARY, clientId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)));
    }

    public ResultActions prepare(long clientId, PreparePaymentRequest request) throws Exception {
        return mockMvc.perform(asUser(clientId, post(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS, clientId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)));
    }

    /** Prepares a payment that is expected to succeed. */
    public PaymentIntent prepared(long clientId, PreparePaymentRequest request) throws Exception {
        return intent(prepare(clientId, request).andExpect(status().isCreated()));
    }

    public ResultActions confirm(PaymentIntent intent, long clientId, String otp) throws Exception {
        return confirm(intent.intentId(), clientId, otp, intent.requisitesHash());
    }

    public ResultActions confirm(String intentId, long clientId, String otp, String requisitesHash) throws Exception {
        return mockMvc.perform(asUser(clientId, post(PaymentProcessorApi.PAYMENT_INTENT_CONFIRM, intentId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new ConfirmPaymentRequest(otp, requisitesHash))));
    }

    public ResultActions cancel(String intentId, long clientId) throws Exception {
        return mockMvc.perform(asUser(clientId, post(PaymentProcessorApi.PAYMENT_INTENT_CANCEL, intentId)));
    }

    public ResultActions read(String intentId, long clientId) throws Exception {
        return mockMvc.perform(asUser(clientId, get(PaymentProcessorApi.PAYMENT_INTENT, intentId)));
    }

    /** The intent as the service reports it now. */
    public PaymentIntent current(String intentId, long clientId) throws Exception {
        return intent(read(intentId, clientId).andExpect(status().isOk()));
    }

    public PaymentIntent intent(ResultActions response) throws Exception {
        return json.readValue(
                response.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), PaymentIntent.class);
    }

    public static MockHttpServletRequestBuilder asUser(long clientId, MockHttpServletRequestBuilder request) {
        return request
                .header(HeaderNames.CLIENT_ID, clientId)
                .header(HeaderNames.USER_ID, Bank.BANK_USER);
    }
}
