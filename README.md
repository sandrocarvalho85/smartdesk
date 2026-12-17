# SmartDesk

SmartDesk is an IT helpdesk project. The current build provides two independent Spring Boot applications with health checks. Authentication, ticket management and persistence are planned.

## Run locally

Use JDK 21. The included Maven launchers use Maven 3.9.16. The first build requires internet access unless the dependencies are cached.

Open the root folder in IntelliJ IDEA and load both Maven projects. Run UserServiceApplication and TicketServiceApplication, or use two PowerShell terminals from the project root.

**User Service**

```powershell
cd user-service
.\mvnw.cmd verify
java -jar target/user-service-0.0.1-SNAPSHOT.jar
```

**Ticket Service**

```powershell
cd ticket-service
.\mvnw.cmd verify
java -jar target/ticket-service-0.0.1-SNAPSHOT.jar
```

Check [User Service health](http://localhost:8081/actuator/health) and [Ticket Service health](http://localhost:8082/actuator/health). Both should report `UP`. Override the default ports with `USER_SERVICE_PORT` and `TICKET_SERVICE_PORT`. Stop each process with Ctrl+C or the IDE Stop button.
