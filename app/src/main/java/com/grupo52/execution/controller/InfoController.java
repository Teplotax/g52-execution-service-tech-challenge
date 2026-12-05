package com.grupo52.execution.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class InfoController {

	private final String servico;
	private final String ambiente;

	public InfoController(@Value("${spring.application.name}") String servico,
						  @Value("${app.ambiente}") String ambiente) {
		this.servico = servico;
		this.ambiente = ambiente;
	}

	@GetMapping("/execution/info")
	public Map<String, String> info() {
		return Map.of("servico", servico, "ambiente", ambiente);
	}
}
