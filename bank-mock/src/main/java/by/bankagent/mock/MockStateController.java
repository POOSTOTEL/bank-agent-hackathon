package by.bankagent.mock;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Control API of the mock, outside the bank specification. */
@RestController
class MockStateController {

    private final MockState state;

    MockStateController(MockState state) {
        this.state = state;
    }

    @PostMapping("/mock/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset() {
        state.reset();
    }
}
