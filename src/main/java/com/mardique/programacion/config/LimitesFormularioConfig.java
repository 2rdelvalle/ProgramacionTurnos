package com.mardique.programacion.config;

import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LimitesFormularioConfig {
    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> limitesFormulario() {
        // 100 fichas incluyen campos ocultos de Thymeleaf además de los visibles.
        return factory -> factory.addConnectorCustomizers(connector -> connector.setMaxParameterCount(6000));
    }
}
