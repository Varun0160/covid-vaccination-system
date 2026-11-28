package com.vaccine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class CovidVaccinationSystemApplication {

	public static void main(String[] args) {
		SpringApplication.run(CovidVaccinationSystemApplication.class, args);
	}

}
