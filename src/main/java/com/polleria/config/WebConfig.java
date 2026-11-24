package com.polleria.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/cliente").setViewName("forward:/cliente/index.html");
        registry.addViewController("/cliente/").setViewName("forward:/cliente/index.html");
        registry.addViewController("/mozo").setViewName("forward:/mozo/index.html");
        registry.addViewController("/mozo/").setViewName("forward:/mozo/index.html");
        registry.addViewController("/cocina").setViewName("forward:/cocina/index.html");
        registry.addViewController("/cocina/").setViewName("forward:/cocina/index.html");
        registry.addViewController("/delivery").setViewName("forward:/delivery/index.html");
        registry.addViewController("/delivery/").setViewName("forward:/delivery/index.html");
        registry.addViewController("/admin").setViewName("forward:/admin/index.html");
        registry.addViewController("/admin/").setViewName("forward:/admin/index.html");
        registry.addViewController("/cajero").setViewName("forward:/cajero/index.html");
        registry.addViewController("/cajero/").setViewName("forward:/cajero/index.html");
    }
}

