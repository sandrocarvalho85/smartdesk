package pt.ulusofona.smartdesk.ticket;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class TicketServiceApplicationTests {

    @Test
    void registersWebComponents(@Autowired WebApplicationContext context) {
        assertThat(context.getBean(DispatcherServlet.class)).isNotNull();
        assertThat(context.getEnvironment().getProperty("spring.application.name"))
                .isEqualTo("ticket-service");
    }
}
