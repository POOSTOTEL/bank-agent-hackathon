package by.bankagent.contracts.agent;

import java.util.List;

public record EvalRunList(List<EvalRun> items) {

    public EvalRunList {
        items = List.copyOf(items);
    }
}
