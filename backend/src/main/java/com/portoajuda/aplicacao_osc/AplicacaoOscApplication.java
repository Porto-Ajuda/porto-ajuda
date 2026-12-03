
package com.portoajuda.aplicacao_osc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.portoajuda.aplicacao_osc.config.SmokeStartupPreflight;

@SpringBootApplication
@EnableScheduling
public class AplicacaoOscApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(AplicacaoOscApplication.class);
		application.addInitializers(new SmokeStartupPreflight());
		application.run(args);
	}
}
