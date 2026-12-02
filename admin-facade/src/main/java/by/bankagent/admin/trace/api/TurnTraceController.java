package by.bankagent.admin.trace.api;

import by.bankagent.admin.trace.TurnTrace;
import by.bankagent.admin.trace.TurnTraceAssembler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The trace of one turn: its steps and the model, tool and bank calls made for it. */
@RestController
class TurnTraceController {

    private final TurnTraceAssembler assembler;

    TurnTraceController(TurnTraceAssembler assembler) {
        this.assembler = assembler;
    }

    @GetMapping("/api/admin/v1/turns/{turnId}/trace")
    TurnTrace trace(@PathVariable String turnId) {
        return assembler.trace(turnId);
    }
}
