package com.cardguard.lifecycle;

import com.cardguard.common.Inputs;

public record LifecycleCommand(String operationId, Long amountMinor) {
    public LifecycleCommand {
        Inputs.externalId(operationId, "operationId");
        if (amountMinor != null) {
            Inputs.amount(amountMinor, "amountMinor");
        }
    }
}
