package by.bankagent.agent.dialog.api;

import by.bankagent.agent.dialog.DialogEventService;
import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.DialogEventRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DialogEventController {

    private final DialogEventService events;

    DialogEventController(DialogEventService events) {
        this.events = events;
    }

    @PostMapping(AgentProcessorApi.EVENTS)
    AgentReply recordEvent(@Valid @RequestBody DialogEventRequest event) {
        return events.record(event);
    }
}
