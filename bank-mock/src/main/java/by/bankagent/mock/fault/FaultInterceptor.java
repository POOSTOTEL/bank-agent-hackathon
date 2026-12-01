package by.bankagent.mock.fault;

import by.bankagent.mock.common.BankOperation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Applies the injected fault to a bank API call that has already passed the request contract. */
@Component
public class FaultInterceptor implements HandlerInterceptor {

    private final FaultRegistry faults;
    private final Pause pause;

    FaultInterceptor(FaultRegistry faults, Pause pause) {
        this.faults = faults;
        this.pause = pause;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getAttribute(BankOperation.REQUEST_ATTRIBUTE) instanceof BankOperation operation) {
            faults.takeFor(operation).ifPresent(this::apply);
        }
        return true;
    }

    private void apply(Fault fault) {
        if (fault.delay().isPositive()) {
            pause.pause(fault.delay());
        }
        if (fault.status() != null) {
            throw fault.toException(fault.status());
        }
    }
}
