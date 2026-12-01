package by.bankagent.agent.turn.api;

import by.bankagent.agent.turn.TurnService;
import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.TurnRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TurnController {

    private final TurnService turns;

    TurnController(TurnService turns) {
        this.turns = turns;
    }

    @PostMapping(AgentProcessorApi.TURNS)
    AgentReply processTurn(@Valid @RequestBody TurnRequest request) {
        return turns.process(request);
    }

    @GetMapping(AgentProcessorApi.TURN)
    AgentReply finishedTurn(@PathVariable String turnId) {
        return turns.finishedTurn(turnId);
    }
}
