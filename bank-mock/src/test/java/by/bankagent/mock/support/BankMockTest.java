package by.bankagent.mock.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
        "bank-mock.seed.location=" + Seeds.ORGANIZERS_LOCATION,
        "bank-mock.execution.scheduling-enabled=false",
        "bank-mock.execution.delay=5s",
        "bank-mock.sign.otp-code=123456",
        "bank-mock.sign.known-user-ids=30700047"
})
@AutoConfigureMockMvc
@Import(TestClockConfiguration.class)
public @interface BankMockTest {
}
