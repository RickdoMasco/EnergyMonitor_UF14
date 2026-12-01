package it.energymonitor.backend;

import it.energymonitor.backend.config.RequiredConfigurationCheck;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class EnergyMonitorBackendApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(EnergyMonitorBackendApplication.class);
		app.addListeners(new RequiredConfigurationCheck());
		app.run(args);
	}

}
