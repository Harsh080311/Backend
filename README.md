# E Store — Spring Boot Backend API

RESTful backend for the **E Store** full-stack e-commerce platform built with **Java 17+**, **Spring Boot 3**, **Spring Security + JWT**, **Spring Data JPA**, **MySQL 8**, **Razorpay**, and a lightweight **TF-IDF RAG AI Chatbot**.

## Setup
1. Ensure MySQL 8 is running on `localhost:3306`.
2. Copy `src/main/resources/application-local.properties.example` to `src/main/resources/application-local.properties` and set your MySQL password and Razorpay keys.
3. Run tests: `mvn test`
4. Start API server (port `8080`): `mvn spring-boot:run`
