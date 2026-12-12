package com.shk.mybudget;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MybudgetApplication {

	public static void main(String[] args) {
		SpringApplication.run(MybudgetApplication.class, args);
	}

}
