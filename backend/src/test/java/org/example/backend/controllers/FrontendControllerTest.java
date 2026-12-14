package org.example.backend.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;

@SpringBootTest
@AutoConfigureMockMvc
class FrontendControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void frontendRoute_isForwardedToIndexHtml() throws Exception {
        mockMvc.perform(get("/loggedin"))
                .andExpect(forwardedUrl("/index.html"));
    }
}
