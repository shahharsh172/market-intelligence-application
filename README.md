# Market Intelligence Application

This is a Spring Boot application designed to scrape, process, and analyze tweet data for market intelligence purposes. It collects tweets, performs sentiment analysis, calculates relevance scores, and provides a REST API to access the processed data.

## Table of Contents

- [Features](#features)
- [Technologies Used](#technologies-used)
- [Prerequisites](#prerequisites)
- [Setup and Installation](#setup-and-installation)
  - [1. Clone the Repository](#1-clone-the-repository)
  - [2. Set Up PostgreSQL Database](#2-set-up-postgresql-database)
  - [3. Configure the Application](#3-configure-the-application)
  - [4. Build and Run](#4-build-and-run)
- [Configuration](#configuration)
- [API Endpoints](#api-endpoints)
- [Project Structure](#project-structure)

## Features

- **Data Scraping**: Collects tweet data from specified sources.
- **Text Processing**: Cleans and preprocesses tweet content for analysis.
- **Sentiment Analysis**: Calculates a sentiment score for each tweet.
- **Data Enrichment**: Calculates engagement scores, signal strength, and market relevance.
- **RESTful API**: Exposes endpoints to search, retrieve, and analyze tweet data.
- **Database Storage**: Persists tweet data in a PostgreSQL database using Spring Data JPA.
- **Caching**: Implements Caffeine cache to improve performance for repetitive tasks.
- **Monitoring**: Includes Actuator endpoints for health checks and metrics.

## Technologies Used

- **Java 17**
- **Spring Boot 3**
- **Spring Data JPA** (Hibernate)
- **Spring Web**
- **Spring Cache**
- **Maven** (for dependency management)
- **PostgreSQL** (for data persistence)
- **Caffeine** (for in-memory caching)
- **Jakarta Validation** (for request validation)

## Prerequisites

Before you begin, ensure you have the following installed:
- **JDK 17** or newer
- **Apache Maven**
- **PostgreSQL** database server
- An IDE of your choice (e.g., IntelliJ IDEA, VS Code)

## Setup and Installation

Follow these steps to get the application up and running.

### 1. Clone the Repository

```bash
git clone <your-repository-url>
cd market-intelligence-application
```

### 2. Set Up PostgreSQL Database

You need to create a database and a user for the application.

```sql
-- Connect to PostgreSQL (e.g., using psql)
CREATE DATABASE market_intelligence;
CREATE USER market_user WITH PASSWORD 'your_secure_password';
GRANT ALL PRIVILEGES ON DATABASE market_intelligence TO market_user;
```

### 3. Configure the Application

The application is configured via `src/main/resources/application.yml`. You can either edit this file directly or use environment variables (recommended for production).

Create or modify `application.yml` with your database credentials:

```yaml
# src/main/resources/application.yml
spring:
  application:
    name: market-intelligence-application
  datasource:
    url: jdbc:postgresql://localhost:5432/market_intelligence
    username: market_user # Your DB username
    password: your_secure_password # Your DB password
    driver-class-name: org.postgresql.Driver
  jpa:
    hibernate:
      ddl-auto: update # Creates/updates the schema on startup
    show-sql: false
# ... other configurations
```

Alternatively, you can set environment variables:

```bash
export DB_HOST=localhost
export DB_PORT=5432
export DB_NAME=market_intelligence
export DB_USER=market_user
export DB_PASSWORD=your_secure_password
```

### 4. Build and Run

Use Maven to build and run the application.

```bash
# Build the project
mvn clean install

# Run the application
mvn spring-boot:run
```

The application will start on `http://localhost:8080`.

## Configuration

Key properties in `application.yml` can be adjusted:

- `server.port`: The port the application runs on (default: `8080`).
- `spring.datasource.*`: Database connection settings.
- `spring.jpa.hibernate.ddl-auto`: Schema generation strategy (`update`, `validate`, `none`).
- `market.intelligence.*`: Application-specific settings like scraper limits and cache configuration.
- `logging.level.*`: Set log levels for different packages.

## API Endpoints

The API is versioned under `/api/v1`.

| Method | Endpoint                               | Description                                                                                             |
|--------|----------------------------------------|---------------------------------------------------------------------------------------------------------|
| `GET`  | `/api/v1/tweets`                       | Retrieves a paginated list of all tweets. Supports sorting. `?page=0&size=10&sort=timestamp,desc`       |
| `GET`  | `/api/v1/tweets/{id}`                  | Retrieves a single tweet by its database ID.                                                            |
| `GET`  | `/api/v1/tweets/search`                | Searches for tweets by keyword, username, or date range. e.g., `?keyword=AI&startDate=2025-01-01`        |
| `GET`  | `/api/v1/tweets/stats`                 | Provides statistics like total tweets, average sentiment, and top hashtags.                             |
| `GET`  | `/api/v1/tweets/sentiment-distribution`| Returns the distribution of tweets across different sentiment scores.                                   |

**Monitoring Endpoints (Actuator):**
- `GET /actuator/health`: Shows application health status.
- `GET /actuator/metrics`: Provides detailed application metrics.
- `GET /actuator/prometheus`: Exposes metrics in Prometheus format.

## Project Structure

```
.
├── src
│   ├── main
│   │   ├── java/com/marketintel
│   │   │   ├── config        # Spring configuration classes (ApplicationConfig, CacheConfig)
│   │   │   ├── controller    # REST API controllers (TweetDataController)
│   │   │   ├── dto           # Data Transfer Objects
│   │   │   ├── entity        # JPA entities (TweetData)
│   │   │   ├── exception     # Custom exception classes and handler
│   │   │   ├── repository    # Spring Data JPA repositories (TweetDataRepository)
│   │   │   └── service       # Business logic services (DataCollectionService, AnalysisService)
│   │   └── resources
│   │       ├── application.yml # Main application configuration
│   │       └── static/         # Static web resources
│   └── test                    # Unit and integration tests
├── pom.xml                     # Maven project configuration
└── README.md                   # This