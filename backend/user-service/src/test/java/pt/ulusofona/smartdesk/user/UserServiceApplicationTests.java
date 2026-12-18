package pt.ulusofona.smartdesk.user;

import jakarta.servlet.Filter;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import pt.ulusofona.smartdesk.user.config.DemoAccountInitializer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:users;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class UserServiceApplicationTests {

    @Test
    void allowsHealthAndRejectsAnonymousAccess(@Autowired WebApplicationContext context,
            @Autowired @Qualifier("springSecurityFilterChain") Filter security) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
    }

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
