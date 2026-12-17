package pt.ulusofona.smartdesk.user;

import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import pt.ulusofona.smartdesk.user.config.DemoAccountInitializer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:users;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class UserServiceApplicationTests {

    @Test
    void skipsDemoAccountsByDefault(@Autowired WebApplicationContext context) {
        assertThat(context.getBeansOfType(DemoAccountInitializer.class)).isEmpty();
    }

    @Test
    void initializesPersistence(@Autowired EntityManagerFactory entityManagerFactory,
                                @Autowired Flyway flyway) {
        assertThat(entityManagerFactory.isOpen()).isTrue();
        assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
    }

    @Test
    void registersWebComponents(@Autowired WebApplicationContext context) {
        assertThat(context.getBean(DispatcherServlet.class)).isNotNull();
        assertThat(context.getEnvironment().getProperty("spring.application.name"))
                .isEqualTo("user-service");
    }
}
