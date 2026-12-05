package com.grupo52.execution.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InfoControllerTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void devolveServicoEAmbiente() throws Exception {
		mvc.perform(get("/execution/info"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.servico").value("execution-service"))
				.andExpect(jsonPath("$.ambiente").value("local"));
	}

	@Test
	void healthEstaNoAr() throws Exception {
		mvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}
}
