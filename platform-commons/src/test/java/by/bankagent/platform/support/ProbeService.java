package by.bankagent.platform.support;

import jakarta.validation.constraints.Min;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/** A bean validated through the method validation proxy, which raises {@code ConstraintViolationException}. */
@Service
@Validated
public class ProbeService {

    public int pageSize(@Min(1) int limit) {
        return limit;
    }
}
