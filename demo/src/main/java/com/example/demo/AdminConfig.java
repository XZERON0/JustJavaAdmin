package com.example.demo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.demo.Entity.Product;
import com.reightvoid.jja.api.JjaAdmin;
@Configuration 
public class AdminConfig {
    @Bean
    public JjaAdmin jjaAdmin() {
        return JjaAdmin.create()
                .register(Product.class, config -> config
                        .name("Products")
                        .path("products")
                        .listDisplay("id", "name", "price")
                        .searchFields("name"));
    }
}
