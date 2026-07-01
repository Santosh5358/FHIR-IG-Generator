package com.example.fshgen.controller;

import com.example.fshgen.TestResources;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConversionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void previewReturnsGeneratedFiles() throws Exception {
        String json = mockMvc.perform(post("/api/convert/preview")
                        .contentType(MediaType.APPLICATION_XML)
                        .content(TestResources.conditionXml()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString();

        assertThat(json).contains("input/fsh/profiles/UKCoreCondition.fsh");
        assertThat(json).contains("Profile: UKCoreCondition");
    }

    @Test
    void downloadReturnsZipArchive() throws Exception {
        byte[] body = mockMvc.perform(post("/api/convert/download")
                        .contentType(MediaType.APPLICATION_XML)
                        .content(TestResources.conditionXml()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        // ZIP magic number "PK\u0003\u0004"
        assertThat(body.length).isGreaterThan(4);
        assertThat(body[0]).isEqualTo((byte) 'P');
        assertThat(body[1]).isEqualTo((byte) 'K');
    }

    @Test
    void invalidXmlReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/convert/preview")
                        .contentType(MediaType.APPLICATION_XML)
                        .content("<broken>"))
                .andExpect(status().isBadRequest());
    }
}
