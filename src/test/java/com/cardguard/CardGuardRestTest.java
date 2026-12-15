package com.cardguard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CardGuardRestTest {
    private static final String AUTH = "/api/v1/authorizations";
    private static final String REQUEST = """
            {
              "authorizationId":"auth_browser_test",
              "cardId":"SYN-CARD-001",
              "merchantId":"merchant_test",
              "merchantCategoryCode":"5734",
              "amountMinor":20000,
              "currency":"USD",
              "country":"US"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Test
    void seededCardSupportsSyntheticAuthorizationReplayAndClearing() throws Exception {
        mvc.perform(get("/api/v1/cards/SYN-CARD-001"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(post(AUTH).contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isOk()).andExpect(jsonPath("$.decision").value("APPROVED"))
                .andExpect(jsonPath("$.availableBalanceMinor").value(230_000));
        mvc.perform(post(AUTH).contentType(MediaType.APPLICATION_JSON).content(REQUEST.replace("20000", "20001")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ID_CONFLICT"));
        mvc.perform(post(AUTH + "/auth_browser_test/clear").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operationId\":\"clear_browser_test\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("CLEARED"))
                .andExpect(jsonPath("$.reservedAmountMinor").value(0));
        mvc.perform(get("/api/v1/accounts/SYN-ACCOUNT-001/ledger"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void rejectsFractionalMinorUnitsAndUnexpectedFields() throws Exception {
        mvc.perform(post(AUTH).contentType(MediaType.APPLICATION_JSON).content(REQUEST.replace("20000", "20000.5")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(post(AUTH).contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST.replace("\"country\":\"US\"", "\"country\":\"US\",\"unexpected\":\"test\"")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}
