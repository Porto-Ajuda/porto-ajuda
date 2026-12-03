package com.portoajuda.aplicacao_osc.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile("smoke")
public class SmokeProfileSafetyConfiguration {
    @Bean
    static BeanFactoryPostProcessor smokeProfileSafetyPreflight(Environment environment) {
        return beanFactory -> SmokeProfileSafety.validate(environment);
    }
}
