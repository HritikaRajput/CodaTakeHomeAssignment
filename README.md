# Round Robin API with Echo Backend

This project implements a Round Robin API that distributes incoming HTTP POST requests to multiple instances of a simple Echo API. The Round Robin logic is custom-coded and follows the Strategy Pattern for extensibility.

## Project Goal

The primary goal of this assignment was to build two distinct applications:

1.  **Application API (Echo API):** A simple HTTP API with a single endpoint that accepts POST requests with any JSON payload and responds with an HTTP 200 status code, echoing the exact JSON payload received. Multiple instances of this API can be run simultaneously (e.g., on different ports).
2.  **Round Robin API:** An HTTP API that receives POST requests and routes them to one of the configured Application API instances using a custom-coded round-robin load-balancing logic. It then relays the response from the chosen Application API back to the client.

Additionally, the project considers:
*   **Downtime Handling:** How the Round Robin API handles unresponsive Application API instances.
*   **Slow API Handling:** How the Round Robin API handles slow Application API instances (using timeouts).
*   **Testing:** How the entire application is tested.

## Project Structure

The project follows a package structure inspired by the `interview-test` project, ensuring clear separation of concerns:

```
CodaTakeHomeAssignment/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/
    │   │   └── org/
    │   │       └── example/
    │   │           ├── core/
    │   │           │   ├── utils/
    │   │           │   │   ├── Json.java
    │   │           │   │   └── Log.java
    │   │           │   └── webserver/
    │   │           │       ├── Request.java
    │   │           │       ├── RequestHandler.java
    │   │           │       ├── Response.java
    │   │           │       └── Webserver.java
    │   │           ├── echo/
    │   │           │   └── Echo.java
    │   │           ├── loadbalancing/
    │   │           │   ├── LoadBalancingStrategy.java
    │   │           │   └── RoundRobinStrategy.java
    │   │           ├── router/
    │   │           │   └── RoundRobinRouter.java
    │   │           ├── EchoServerMain.java
    │   │           └── RouterServerMain.java
    │   └── resources/
    └── test/
        └── java/
            └── org/
                └── example/
                    ├── echo/
                    │   └── EchoTest.java
                    └── router/
                        └── RoundRobinRouterTest.java
```

### Key Components

*   **`Main`**: The entry point, initializes and starts Echo and Round Robin API instances.
*   **`core.webserver.*`**: Custom HTTP server implementation based on `com.sun.net.httpserver.HttpServer`.
*   **`core.utils.*`**: Utility classes for JSON (`Json`), logging (`Log`).
*   **`echo.Echo`**: Implements the Echo API endpoint (`/echo`).
*   **`loadbalancing.*`**: Contains the `LoadBalancingStrategy` interface and `RoundRobinStrategy` implementation.
*   **`router.RoundRobinRouter`**: Implements the Round Robin API endpoint (`/route`) with an injected load balancing strategy and fault tolerance.
*   **`test.*`**: Tests for Echo and Round Robin APIs.

## Setup and Run Instructions

### Prerequisites

*   Java Development Kit (JDK) 17 or higher
*   Apache Maven 3.x

### 1. Clone the repository (if not already done)

```bash
git clone <repository-url>
cd CodaTakeHomeAssignment
```

### 2. Build the project

Navigate to the project root directory and run the Maven clean install command:

```bash
mvn clean install
```
This command compiles the source code, runs tests, and packages the application into a JAR file.

### 3. Run the application

To run the applications, you will need to start the Echo API instances and the Round Robin API (Router) separately. This allows to individually manage and stop Echo API instances to test fault tolerance.

**To start a single Echo API instance:**

```bash
mvn exec:java@run-echo-server -Dexec.args="[port]"
```
*   `[port]`: The port for this Echo API instance (e.g., 8080, 8082, 8083).
*   The endpoint path for this Echo API instance is now hardcoded to `/echo`.

**Example: Start Echo API instances**

```bash
mvn exec:java@run-echo-server -Dexec.args="8080"
mvn exec:java@run-echo-server -Dexec.args="8082"
mvn exec:java@run-echo-server -Dexec.args="8083"
```
*(You will need to run each of these commands in a separate terminal window/tab to keep them running in the background.)*

**To start the Round Robin API (Router):**

```bash
mvn exec:java@run-router-server -Dexec.args="[router_port] [echo_url_1] [echo_url_2] ... [echo_url_N]"
```

*   `router_port` (optional): The port for the Round Robin API (default: 9000).
*   `echo_url_1`, `echo_url_2`, ... `echo_url_N` (optional): Full URLs of the running Echo API instances (e.g., "http://localhost:8080/echo"). If no URLs are provided, defaults to `http://localhost:8080/echo`, `http://localhost:8082/echo`, `http://localhost:8083/echo`.

**Example: Start Router with default Echo instances**

```bash
mvn exec:java@run-router-server
```

**Example: Start Router with custom Echo instances**

```bash
mvn exec:java@run-router-server -Dexec.args="9000 http://localhost:8100/echo http://localhost:8101/echo"
```

### 4. Test the Round Robin API

Once the application is running, you can use `curl` to send POST requests to the Round Robin API. Observe the console output of the `mvn exec:java` command to see the requests being distributed among the Echo API instances.

**Example `curl` command:**

```bash
curl -X POST -H "Content-Type: application/json" -d '{"game":"Mobile Legends", "gamerID":"GYUTDTE", "points":20}' http://localhost:9000/route
```

**Expected behavior:**
*   Each time you run the `curl` command, the request will be forwarded to a different Echo API instance (8080, then 8082, then 8083, then back to 8080, and so on).
*   The Round Robin API will respond with an HTTP 200 status code and echo the exact JSON payload you sent.
*   If an Echo API instance becomes unresponsive (e.g., if you manually stop one), the Round Robin API will detect it, mark it as down, and skip it for subsequent requests, continuing to distribute to the remaining active instances.


### To run the tests:

```bash
mvn test
```

*   `EchoTest.java`: Verifies the functionality of the Echo API.
*   `RoundRobinRouterTest.java`: Verifies the round-robin distribution logic and fault tolerance (handling instance downtime) of the Round Robin API.