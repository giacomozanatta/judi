package com.giazan.judi.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.jdi.request.StepRequest;

public class StepIntoHandler extends StepOverHandler {
    @Override public String getName() { return "step_into"; }

    @Override public String getDescription() {
        return "Executes one step into (descends into method calls) in the specified thread and waits for completion.";
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        return doStep(args, StepRequest.STEP_INTO);
    }
}
