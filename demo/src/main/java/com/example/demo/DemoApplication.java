package com.example.demo;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import com.example.demo.Entity.Product;
import com.reightvoid.jja.core.AdminRegistry;
import com.reightvoid.jja.metadata.EntityMetadata;
import com.reightvoid.jja.metadata.EntityMetadataService;

@SpringBootApplication
public class DemoApplication {

	public static void main(String[] args) {
		SpringApplication.run(DemoApplication.class, args);
	}

	@Bean
	CommandLineRunner checkJja(AdminRegistry registry) {
		return args -> {
			registry.getAll().forEach(model -> System.out.printf(
					"Registered: %s -> %s%n",
					model.path(),
					model.entityClass().getSimpleName()));
		};
	}

	@Bean
	CommandLineRunner metadataTest(
			EntityMetadataService metadataService) {
		return args -> {
			EntityMetadata metadata = metadataService.getMetadata(Product.class);

			System.out.println("Entity: " + metadata.entityName());
			System.out.println("Java type: " + metadata.javaType());
			System.out.println("ID: " + metadata.idField());

			metadata.fields().forEach(System.out::println);
		};
	}
}
