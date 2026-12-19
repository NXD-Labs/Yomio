package com.code.DayTracker.integrations.translation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SpanishTranslationClientTests {
    @Test
    void translatesToSpanishUsingConfiguredServiceAndCachesResults() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://translator:5000/translate"))
                .andExpect(jsonPath("$.source").value("auto"))
                .andExpect(jsonPath("$.target").value("es"))
                .andExpect(jsonPath("$.q").value("A new adventure"))
                .andRespond(withSuccess("{\"translatedText\":\"Una nueva aventura\"}", MediaType.APPLICATION_JSON));
        var client = new SpanishTranslationClient(builder, "http://translator:5000/translate", "");
        assertThat(client.translate("A new adventure")).isEqualTo("Una nueva aventura");
        assertThat(client.translate("A new adventure")).isEqualTo("Una nueva aventura");
        server.verify();
    }
}
