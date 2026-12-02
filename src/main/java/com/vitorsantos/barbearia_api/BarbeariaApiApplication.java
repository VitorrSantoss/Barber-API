package com.vitorsantos.barbearia_api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.vitorsantos.barbearia_api.config.FusoHorarioListener;

@EnableScheduling
@SpringBootApplication
public class BarbeariaApiApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(BarbeariaApiApplication.class);
		app.addListeners(new FusoHorarioListener());
		app.run(args);
	}

}
